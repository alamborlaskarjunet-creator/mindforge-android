package com.example.data.tutor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Private, memory-safe attachment manager for Aevyra AI Tutor.
 * - Uses zero-permission SAF / Photo Picker URIs and private FileProvider camera captures.
 * - Downsamples large photos off the main thread so 48 MP camera images never cause OOMs.
 * - Extracts readable text from TXT/MD/CSV and OOXML DOCX files natively (no POI bloat).
 * - Never uploads anything until the user explicitly sends the message.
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
        private val SUPPORTED_TEXT_EXTENSIONS = setOf("txt", "md", "csv", "json", "py", "java", "kt", "c", "cpp", "js", "ts", "html", "xml")
        private val SUPPORTED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif")
    }

    private val attachmentsDir: File
        get() = File(context.filesDir, "tutor_attachments").apply { if (!exists()) mkdirs() }

    private val cameraDir: File
        get() = File(context.cacheDir, "camera_captures").apply { if (!exists()) mkdirs() }

    fun createCameraCaptureUri(): Pair<Uri, File> {
        val file = File(cameraDir, "cap_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return uri to file
    }

    suspend fun importFromUri(uri: Uri, fromCamera: Boolean = false): Result<TutorAttachment> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri).orEmpty().lowercase()
            val (rawName, reportedSize) = queryDisplayNameAndSize(uri)
            val ext = rawName.substringAfterLast('.', "").lowercase()
            val displayName = rawName.ifBlank { if (fromCamera) "Camera Photo.jpg" else "Attachment" }.take(80)

            return@withContext when {
                fromCamera || detectedMime.startsWith("image/") || ext in SUPPORTED_IMAGE_EXTENSIONS -> {
                    importImage(uri, displayName, reportedSize, fromCamera)
                }
                detectedMime == "application/pdf" || ext == "pdf" -> {
                    importPdf(uri, displayName, reportedSize)
                }
                detectedMime.contains("wordprocessingml.document") || ext == "docx" -> {
                    importDocx(uri, displayName, reportedSize)
                }
                detectedMime.startsWith("text/") || ext in SUPPORTED_TEXT_EXTENSIONS -> {
                    importTextFile(uri, displayName, detectedMime.ifBlank { "text/plain" }, reportedSize)
                }
                else -> Result.failure(
                    IllegalArgumentException(
                        "Unsupported file type (${ext.ifBlank { detectedMime.ifBlank { "unknown" } }}). Supported: PDF, TXT, DOCX, MD, CSV, and images."
                    )
                )
            }
        } catch (e: SecurityException) {
            Result.failure(IllegalArgumentException("Permission to read the selected file was denied. Please pick it again."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun importImage(
        uri: Uri,
        displayName: String,
        reportedSize: Long,
        fromCamera: Boolean,
    ): Result<TutorAttachment> {
        if (reportedSize > MAX_IMAGE_SOURCE_BYTES) {
            return Result.failure(IllegalArgumentException("Image exceeds the 25 MB limit."))
        }
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: return Result.failure(IOException("Unable to open the selected image."))

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return Result.failure(IllegalArgumentException("The selected image appears to be invalid or unreadable."))
        }

        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_EDGE_PX)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: return Result.failure(IOException("Failed to decode image."))

        val oriented = applyExifRotationIfNeeded(uri, decoded)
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

        val sizeBytes = destFile.length()
        if (sizeBytes <= 0L) {
            destFile.delete()
            return Result.failure(IOException("Saved image is empty."))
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
    }

    private fun importPdf(uri: Uri, displayName: String, reportedSize: Long): Result<TutorAttachment> {
        if (reportedSize > MAX_PDF_BYTES) {
            return Result.failure(IllegalArgumentException("PDF exceeds the 18 MB limit for safe AI analysis."))
        }
        val destFile = File(attachmentsDir, "pdf_${UUID.randomUUID()}.pdf")
        var bytesWritten = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    bytesWritten += read
                    if (bytesWritten > MAX_PDF_BYTES) {
                        destFile.delete()
                        return Result.failure(IllegalArgumentException("PDF exceeds the 18 MB limit for safe AI analysis."))
                    }
                    output.write(buffer, 0, read)
                }
            }
        } ?: return Result.failure(IOException("Unable to open the selected PDF file."))

        if (bytesWritten == 0L) {
            destFile.delete()
            return Result.failure(IOException("The selected PDF file is empty."))
        }

        val pages = countPdfPages(destFile)
        return Result.success(
            TutorAttachment(
                id = UUID.randomUUID().toString(),
                displayName = displayName,
                mimeType = "application/pdf",
                kind = TutorAttachmentKind.PDF,
                sizeBytes = bytesWritten,
                localFilePath = destFile.absolutePath,
                pageCount = pages,
            )
        )
    }

    private fun importDocx(uri: Uri, displayName: String, reportedSize: Long): Result<TutorAttachment> {
        if (reportedSize > MAX_DOCX_BYTES) {
            return Result.failure(IllegalArgumentException("DOCX file exceeds the 10 MB limit."))
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes()
        } ?: return Result.failure(IOException("Unable to open the selected DOCX file."))

        if (bytes.size > MAX_DOCX_BYTES) {
            return Result.failure(IllegalArgumentException("DOCX file exceeds the 10 MB limit."))
        }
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
                sizeBytes = bytes.size.toLong(),
                localFilePath = destFile.absolutePath,
                extractedText = extracted.take(MAX_EXTRACTED_CHARS),
            )
        )
    }

    private fun importTextFile(
        uri: Uri,
        displayName: String,
        mimeType: String,
        reportedSize: Long,
    ): Result<TutorAttachment> {
        if (reportedSize > MAX_TEXT_BYTES) {
            return Result.failure(IllegalArgumentException("Text file exceeds the 2 MB limit."))
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return Result.failure(IOException("Unable to open the selected text file."))
        if (bytes.size > MAX_TEXT_BYTES) {
            return Result.failure(IllegalArgumentException("Text file exceeds the 2 MB limit."))
        }
        val text = String(bytes, Charsets.UTF_8).trim().take(MAX_EXTRACTED_CHARS)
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
                sizeBytes = bytes.size.toLong(),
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
                    TutorAttachmentPayload(
                        displayName = att.displayName,
                        mimeType = att.mimeType,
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

    private fun applyExifRotationIfNeeded(uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = android.media.ExifInterface(stream)
                exif.getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: android.media.ExifInterface.ORIENTATION_NORMAL
            val degrees = when (orientation) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (degrees == 0f) bitmap else {
                val matrix = Matrix().apply { postRotate(degrees) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        } catch (_: Exception) {
            bitmap
        }
    }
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
