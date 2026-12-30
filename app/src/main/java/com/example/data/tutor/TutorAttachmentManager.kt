package com.example.data.tutor

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import android.util.Xml
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipInputStream

private const val TAG = "TutorAttachmentMgr"

/**
 * Private, memory-safe attachment manager for Aevyra AI Tutor.
 * - Uses zero-permission SAF / Photo Picker URIs and private FileProvider camera captures.
 * - Stages every incoming content:// URI ONCE into private cache before decoding, eliminating
 *   multi-open failures ("Unable to open the selected image") on Android Photo Picker and OEM galleries.
 * - Detects real file types from MIME type, extension, AND magic-byte signatures.
 * - Decodes images with BitmapFactory + EXIF orientation/flip matrix, with ImageDecoder fallback
 *   on API 28+ for HEIC/HEIF/AVIF and tricky OEM images.
 * - Extracts readable text from TXT/MD/CSV/code and OOXML DOCX files natively.
 * - Never uploads anything until the user explicitly taps Send.
 */
class TutorAttachmentManager(private val context: Context) {

    companion object {
        const val MAX_ATTACHMENTS_PER_MESSAGE = 4
        const val MAX_TOTAL_INLINE_BYTES = 18L * 1024L * 1024L
        const val MAX_PDF_BYTES = 18L * 1024L * 1024L
        const val MAX_DOCX_BYTES = 10L * 1024L * 1024L
        const val MAX_TEXT_BYTES = 2L * 1024L * 1024L
        const val MAX_IMAGE_SOURCE_BYTES = 25L * 1024L * 1024L
        const val MAX_IMAGE_EDGE_PX = 1600
        const val MAX_EXTRACTED_CHARS = 50_000
        private const val JPEG_QUALITY = 82
        private val SUPPORTED_TEXT_EXTENSIONS = setOf(
            "txt", "md", "csv", "json", "py", "java", "kt", "c", "cpp", "js", "ts", "html", "xml",
        )
        private val SUPPORTED_IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "avif",
        )
    }

    private val attachmentsDir: File
        get() = File(context.filesDir, "tutor_attachments").apply { if (!exists()) mkdirs() }

    private val cameraDir: File
        get() = File(context.cacheDir, "camera_captures").apply { if (!exists()) mkdirs() }

    private val stagingDir: File
        get() = File(context.cacheDir, "import_staging").apply { if (!exists()) mkdirs() }

    fun createCameraCaptureUri(): Pair<Uri, File> {
        val file = File(cameraDir, "cap_${UUID.randomUUID()}.jpg")
        file.parentFile?.mkdirs()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return uri to file
    }

    /**
     * Attempts to persist read permission for SAF OpenMultipleDocuments URIs.
     * Safely ignores SecurityException on transient Photo Picker URIs that disallow persistence.
     */
    fun tryTakePersistableReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    suspend fun importFromUri(uri: Uri, fromCamera: Boolean = false): Result<TutorAttachment> = withContext(Dispatchers.IO) {
        var stagedFile: File? = null
        try {
            val resolver = context.contentResolver
            val reportedMime = runCatching { resolver.getType(uri).orEmpty().lowercase() }.getOrDefault("")
            val (rawName, reportedSize) = queryDisplayNameAndSize(uri)
            val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }.orEmpty()
            val chosenName = rawName.ifBlank { fallbackName }
            val ext = chosenName.substringAfterLast('.', "").lowercase()
            val displayName = chosenName.ifBlank { if (fromCamera) "Camera Photo.jpg" else "Attachment" }.take(80)

            // Early size guard if provider accurately reports a huge file.
            if (reportedSize > MAX_IMAGE_SOURCE_BYTES && (fromCamera || reportedMime.startsWith("image/") || ext in SUPPORTED_IMAGE_EXTENSIONS)) {
                return@withContext Result.failure(IllegalArgumentException("Image exceeds the 25 MB limit."))
            }

            // Stage the URI content ONCE into a private local file so downstream readers never
            // re-open a transient content:// URI or assume a filesystem path exists.
            val stageResult = stageUriToTempFile(uri, maxBytes = MAX_IMAGE_SOURCE_BYTES)
            stagedFile = stageResult.getOrElse { err ->
                Log.w(TAG, "Failed to stage URI (scheme=${uri.scheme}, mime=$reportedMime): ${err.message}")
                return@withContext Result.failure(err)
            }

            val stagedSize = stagedFile.length()
            if (stagedSize <= 0L) {
                return@withContext Result.failure(
                    IOException("The selected file is empty (0 bytes) or could not be read from the provider.")
                )
            }

            val sniffedMime = sniffMimeFromFile(stagedFile)
            val effectiveMime = when {
                sniffedMime != null -> sniffedMime
                reportedMime.isNotBlank() && reportedMime != "application/octet-stream" -> reportedMime
                else -> mimeFromExtension(ext)
            }
            val effectiveName = ensureSensibleExtension(displayName, effectiveMime)

            return@withContext when {
                fromCamera || effectiveMime.startsWith("image/") || ext in SUPPORTED_IMAGE_EXTENSIONS -> {
                    importStagedImage(stagedFile, effectiveName, fromCamera)
                }
                effectiveMime == "application/pdf" || ext == "pdf" -> {
                    importStagedPdf(stagedFile, effectiveName, stagedSize)
                }
                effectiveMime.contains("wordprocessingml.document") || ext == "docx" -> {
                    importStagedDocx(stagedFile, effectiveName, stagedSize)
                }
                effectiveMime.startsWith("text/") || ext in SUPPORTED_TEXT_EXTENSIONS -> {
                    importStagedText(stagedFile, effectiveName, effectiveMime.ifBlank { "text/plain" }, stagedSize)
                }
                else -> Result.failure(
                    IllegalArgumentException(
                        "Unsupported file type (${ext.ifBlank { effectiveMime.ifBlank { "unknown" } }}). " +
                            "Supported: PDF, TXT, DOCX, MD, CSV, and images (JPEG, PNG, WebP, HEIC)."
                    )
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException reading attachment URI", e)
            Result.failure(IllegalArgumentException("Permission to read the selected file was denied. Please pick it again."))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to import attachment (${e.javaClass.simpleName}): ${e.message}")
            Result.failure(e)
        } finally {
            stagedFile?.let { runCatching { if (it.exists()) it.delete() } }
        }
    }

    private fun stageUriToTempFile(uri: Uri, maxBytes: Long): Result<File> {
        val resolver = context.contentResolver
        val tempFile = File(stagingDir, "stage_${UUID.randomUUID()}.bin")
        val inputStream = try {
            // Try openInputStream first, then AssetFileDescriptor, then ParcelFileDescriptor fallback.
            resolver.openInputStream(uri)
                ?: resolver.openAssetFileDescriptor(uri, "r")?.createInputStream()
                ?: resolver.openFileDescriptor(uri, "r")?.let { pfd ->
                    ParcelFileDescriptor.AutoCloseInputStream(pfd)
                }
        } catch (e: SecurityException) {
            return Result.failure(
                IllegalArgumentException("Permission to read the selected image or file expired. Please select it again.")
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to open URI stream (${e.javaClass.simpleName}): ${e.message}")
            null
        } ?: return Result.failure(
            IOException("Unable to open the selected file. Try choosing it from Photos or downloading it locally first.")
        )

        return try {
            var total = 0L
            inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > maxBytes) {
                            tempFile.delete()
                            return Result.failure(
                                IllegalArgumentException("Selected file exceeds the ${maxBytes / (1024L * 1024L)} MB limit.")
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            Result.success(tempFile)
        } catch (e: SecurityException) {
            tempFile.delete()
            Result.failure(
                IllegalArgumentException("Permission to read the selected file was denied. Please pick it again.")
            )
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(IOException("Unable to read the selected file (${e.message ?: e.javaClass.simpleName})."))
        }
    }

    private fun importStagedImage(
        stagedFile: File,
        displayName: String,
        fromCamera: Boolean,
    ): Result<TutorAttachment> {
        var bitmap: Bitmap? = null
        var alreadyOriented = false
        try {
            // Primary path: memory-safe BitmapFactory bounds + subsampled decode.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(stagedFile.absolutePath, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_EDGE_PX)
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                bitmap = BitmapFactory.decodeFile(stagedFile.absolutePath, decodeOpts)
            }

            // Fallback path (API 28+): handles HEIC/HEIF/AVIF/animated WebP/tricky OEM JPEGs.
            if (bitmap == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                bitmap = decodeWithImageDecoder(stagedFile, MAX_IMAGE_EDGE_PX)
                alreadyOriented = bitmap != null
            }

            val decoded = bitmap ?: return Result.failure(
                IllegalArgumentException(
                    "The selected image format is unsupported or corrupted. Please try a JPEG, PNG, or WebP image."
                )
            )

            val oriented = if (alreadyOriented) {
                decoded
            } else {
                applyExifTransform(stagedFile.absolutePath, decoded)
            }
            val scaled = scaleDownIfNeeded(oriented, MAX_IMAGE_EDGE_PX)

            val destFile = File(attachmentsDir, "img_${UUID.randomUUID()}.jpg")
            destFile.outputStream().use { out ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    destFile.delete()
                    return Result.failure(IOException("Could not save compressed image preview."))
                }
            }
            if (scaled !== oriented) scaled.recycle()
            if (oriented !== decoded) oriented.recycle()
            decoded.recycle()
            bitmap = null

            val sizeBytes = destFile.length()
            if (sizeBytes <= 0L) {
                destFile.delete()
                return Result.failure(IOException("Saved image preview is empty."))
            }

            return Result.success(
                TutorAttachment(
                    id = UUID.randomUUID().toString(),
                    displayName = displayName,
                    mimeType = "image/jpeg",
                    kind = TutorAttachmentKind.IMAGE,
                    sizeBytes = sizeBytes,
                    localFilePath = destFile.absolutePath,
                    fromCamera = fromCamera,
                )
            )
        } catch (oom: OutOfMemoryError) {
            bitmap?.recycle()
            Log.e(TAG, "OOM decoding image", oom)
            return Result.failure(IllegalArgumentException("Image resolution is too large for available memory."))
        } catch (e: Exception) {
            bitmap?.recycle()
            Log.w(TAG, "Image decode failed (${e.javaClass.simpleName}): ${e.message}")
            return Result.failure(
                IllegalArgumentException("Unable to decode the selected image. Try another photo or screenshot.")
            )
        }
    }

    private fun decodeWithImageDecoder(file: File, maxEdge: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val largest = maxOf(w, h)
                if (largest > maxEdge && w > 0 && h > 0) {
                    val ratio = maxEdge.toFloat() / largest.toFloat()
                    decoder.setTargetSize(
                        (w * ratio).toInt().coerceAtLeast(1),
                        (h * ratio).toInt().coerceAtLeast(1),
                    )
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "ImageDecoder fallback failed: ${err.message}")
        }.getOrNull()
    }

    private fun importStagedPdf(stagedFile: File, displayName: String, sizeBytes: Long): Result<TutorAttachment> {
        if (sizeBytes > MAX_PDF_BYTES) {
            return Result.failure(IllegalArgumentException("PDF exceeds the 18 MB limit for safe AI analysis."))
        }
        val destFile = File(attachmentsDir, "pdf_${UUID.randomUUID()}.pdf")
        stagedFile.copyTo(destFile, overwrite = true)
        val pages = countPdfPages(destFile)
        return Result.success(
            TutorAttachment(
                id = UUID.randomUUID().toString(),
                displayName = displayName,
                mimeType = "application/pdf",
                kind = TutorAttachmentKind.PDF,
                sizeBytes = destFile.length(),
                localFilePath = destFile.absolutePath,
                pageCount = pages,
            )
        )
    }

    private fun importStagedDocx(stagedFile: File, displayName: String, sizeBytes: Long): Result<TutorAttachment> {
        if (sizeBytes > MAX_DOCX_BYTES) {
            return Result.failure(IllegalArgumentException("DOCX file exceeds the 10 MB limit."))
        }
        val bytes = stagedFile.readBytes()
        val extracted = extractDocxText(bytes)
        if (extracted.isBlank()) {
            return Result.failure(IllegalArgumentException("No readable text was found inside this DOCX document."))
        }
        val destFile = File(attachmentsDir, "docx_${UUID.randomUUID()}.txt")
        destFile.writeText(extracted.take(MAX_EXTRACTED_CHARS), Charsets.UTF_8)
        return Result.success(
            TutorAttachment(
                id = UUID.randomUUID().toString(),
                displayName = displayName,
                mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                kind = TutorAttachmentKind.DOCX,
                sizeBytes = sizeBytes,
                localFilePath = destFile.absolutePath,
                extractedText = extracted.take(MAX_EXTRACTED_CHARS),
            )
        )
    }

    private fun importStagedText(
        stagedFile: File,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
    ): Result<TutorAttachment> {
        if (sizeBytes > MAX_TEXT_BYTES) {
            return Result.failure(IllegalArgumentException("Text file exceeds the 2 MB limit."))
        }
        val text = stagedFile.readText(Charsets.UTF_8).trim().take(MAX_EXTRACTED_CHARS)
        if (text.isBlank()) {
            return Result.failure(IllegalArgumentException("The selected file contains no readable text."))
        }
        val destFile = File(attachmentsDir, "txt_${UUID.randomUUID()}.txt")
        destFile.writeText(text, Charsets.UTF_8)
        return Result.success(
            TutorAttachment(
                id = UUID.randomUUID().toString(),
                displayName = displayName,
                mimeType = mimeType,
                kind = TutorAttachmentKind.TEXT,
                sizeBytes = sizeBytes,
                localFilePath = destFile.absolutePath,
                extractedText = text,
            )
        )
    }

    suspend fun buildPayloads(attachments: List<TutorAttachment>): List<TutorAttachmentPayload> = withContext(Dispatchers.IO) {
        var inlineUsed = 0L
        attachments.mapNotNull { att ->
            val file = File(att.localFilePath)
            if (!file.exists() || !file.isFile) return@mapNotNull null
            when (att.kind) {
                TutorAttachmentKind.IMAGE, TutorAttachmentKind.PDF -> {
                    val len = file.length()
                    if (inlineUsed + len > MAX_TOTAL_INLINE_BYTES) {
                        throw IllegalArgumentException("Combined attachments exceed the 18 MB AI request limit. Remove a file and try again.")
                    }
                    inlineUsed += len
                    val normalizedMime = if (att.kind == TutorAttachmentKind.IMAGE) {
                        normalizeImageMimeType(att.mimeType)
                    } else {
                        "application/pdf"
                    }
                    TutorAttachmentPayload(
                        displayName = att.displayName,
                        mimeType = normalizedMime,
                        kind = att.kind,
                        inlineBytes = file.readBytes(),
                    )
                }
                TutorAttachmentKind.TEXT, TutorAttachmentKind.DOCX -> {
                    val text = runCatching { file.readText(Charsets.UTF_8).take(MAX_EXTRACTED_CHARS) }
                        .getOrDefault(att.extractedText)
                    if (text.isBlank()) null else TutorAttachmentPayload(
                        displayName = att.displayName,
                        mimeType = att.mimeType,
                        kind = att.kind,
                        extractedText = text,
                    )
                }
            }
        }
    }

    suspend fun deleteLocalAttachment(path: String?) = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext
        runCatching {
            val file = File(path)
            if (file.exists() && file.canonicalPath.startsWith(attachmentsDir.canonicalPath)) {
                file.delete()
            }
        }
    }

    suspend fun deleteTempCameraFile(file: File?) = withContext(Dispatchers.IO) {
        if (file == null) return@withContext
        runCatching {
            if (file.exists() && file.canonicalPath.startsWith(cameraDir.canonicalPath)) {
                file.delete()
            }
        }
    }

    suspend fun deleteAttachments(items: List<TutorAttachment>) {
        items.forEach { deleteLocalAttachment(it.localFilePath) }
    }

    private fun countPdfPages(file: File): Int = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { it.pageCount }
        }
    } catch (_: Exception) {
        0
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = ""
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Display name query failed gracefully (${err.javaClass.simpleName})")
        }
        return name to size
    }

    private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        while (width / sample > maxEdge * 2 || height / sample > maxEdge * 2) {
            sample *= 2
        }
        return sample
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun applyExifTransform(filePath: String, bitmap: Bitmap): Bitmap {
        return try {
            val exif = ExifInterface(filePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
            val matrix = exifOrientationMatrix(orientation) ?: return bitmap
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun exifOrientationMatrix(orientation: Int): Matrix? {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                m.setRotate(180f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.setRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.setRotate(-90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
            else -> return null
        }
        return m
    }

    private fun sniffMimeFromFile(file: File): String? = runCatching {
        val header = ByteArray(16)
        val read = FileInputStream(file).use { it.read(header) }
        if (read <= 0) null else sniffMimeFromBytes(header.copyOf(read))
    }.getOrNull()

    private fun ensureSensibleExtension(displayName: String, mime: String): String {
        if (displayName.contains('.')) return displayName
        val ext = when (mime.lowercase()) {
            "image/jpeg" -> ".jpg"
            "image/png" -> ".png"
            "image/webp" -> ".webp"
            "image/gif" -> ".gif"
            "image/heic", "image/heif" -> ".heic"
            "application/pdf" -> ".pdf"
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> ".docx"
            "text/plain" -> ".txt"
            else -> ""
        }
        return if (ext.isNotEmpty()) "$displayName$ext" else displayName
    }
}

internal fun normalizeImageMimeType(rawMime: String?): String = when (rawMime?.lowercase()?.trim()) {
    "image/png" -> "image/png"
    "image/webp" -> "image/webp"
    "image/jpg", "image/jpeg", "", null -> "image/jpeg"
    else -> "image/jpeg"
}

internal fun sniffMimeFromBytes(header: ByteArray): String? {
    if (header.size >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
        return "image/jpeg"
    }
    if (header.size >= 8 &&
        header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
        header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
    ) {
        return "image/png"
    }
    if (header.size >= 12 &&
        String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
        String(header, 8, 4, Charsets.US_ASCII) == "WEBP"
    ) {
        return "image/webp"
    }
    if (header.size >= 4 && String(header, 0, 4, Charsets.US_ASCII) == "GIF8") {
        return "image/gif"
    }
    if (header.size >= 2 && header[0] == 0x42.toByte() && header[1] == 0x4D.toByte()) {
        return "image/bmp"
    }
    if (header.size >= 12 && String(header, 4, 4, Charsets.US_ASCII) == "ftyp") {
        val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase()
        if (brand in setOf("heic", "heix", "hevc", "hevx", "mif1", "msf1")) return "image/heic"
        if (brand == "avif" || brand == "avis") return "image/avif"
    }
    if (header.size >= 5 && String(header, 0, 5, Charsets.US_ASCII) == "%PDF-") {
        return "application/pdf"
    }
    if (header.size >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
        header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
    ) {
        return "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    }
    return null
}

private fun mimeFromExtension(ext: String): String = when (ext.lowercase()) {
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "bmp" -> "image/bmp"
    "heic", "heif" -> "image/heic"
    "avif" -> "image/avif"
    "pdf" -> "application/pdf"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    "md" -> "text/markdown"
    "csv" -> "text/csv"
    "json" -> "application/json"
    "txt", "py", "java", "kt", "c", "cpp", "js", "ts", "html", "xml" -> "text/plain"
    else -> ""
}

/**
 * Pure JVM OOXML DOCX text extractor (shared with unit tests!).
 * Extracts paragraphs, line breaks, tabs, and table cells from `word/document.xml`
 * while ignoring styling XML and safely capping output size.
 */
internal fun extractDocxText(docxBytes: ByteArray, maxChars: Int = TutorAttachmentManager.MAX_EXTRACTED_CHARS): String {
    ZipInputStream(ByteArrayInputStream(docxBytes)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
            if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                val xmlBytes = zis.readBytes()
                val parser = Xml.newPullParser()
                parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
                val out = StringBuilder()
                var event = parser.eventType
                var insideText = false
                while (event != XmlPullParser.END_DOCUMENT && out.length < maxChars) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            val local = parser.name.substringAfter(':')
                            when (local) {
                                "t" -> insideText = true
                                "tab" -> out.append('\t')
                                "br", "cr" -> out.append('\n')
                            }
                        }
                        XmlPullParser.TEXT -> {
                            if (insideText) out.append(parser.text)
                        }
                        XmlPullParser.END_TAG -> {
                            val local = parser.name.substringAfter(':')
                            when (local) {
                                "t" -> insideText = false
                                "p" -> if (out.isNotEmpty() && out.last() != '\n') out.append('\n')
                                "tc" -> out.append("  ")
                            }
                        }
                    }
                    event = parser.next()
                }
                return out.toString()
                    .lines()
                    .joinToString("\n") { it.trimEnd() }
                    .replace(Regex("\n{3,}"), "\n\n")
                    .trim()
                    .take(maxChars)
            }
            zis.closeEntry()
            entry = zis.nextEntry
        }
    }
    return ""
}
