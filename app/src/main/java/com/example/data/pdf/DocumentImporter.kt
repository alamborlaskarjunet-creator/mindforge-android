package com.example.data.pdf

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.data.local.MaterialSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class ImportedDocument(
    val displayTitle: String,
    val sourceType: MaterialSourceType,
    val textContent: String,
    val localFilePath: String?,
    val mimeType: String?,
    val pageCount: Int,
)

class DocumentImporter(private val context: Context) {

    companion object {
        // Stay safely under Firebase AI Logic inline media limits (20 MB) and keep memory lean.
        const val MAX_PDF_BYTES = 18L * 1024L * 1024L
        const val MAX_TEXT_BYTES = 2L * 1024L * 1024L
        const val MAX_TEXT_CHARS = 120_000
    }

    private val materialsDir: File
        get() = File(context.filesDir, "materials").apply { if (!exists()) mkdirs() }

    suspend fun importFromUri(uri: Uri): Result<ImportedDocument> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri).orEmpty().lowercase()
            val (rawName, reportedSize) = queryDisplayNameAndSize(uri)
            val title = rawName
                .substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .take(80)
                .ifBlank { "Imported Study Material" }

            val isPdf = detectedMime.contains("pdf") || rawName.endsWith(".pdf", ignoreCase = true)

            if (isPdf) {
                if (reportedSize > MAX_PDF_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("PDF exceeds the 18 MB limit for safe on-device processing.")
                    )
                }
                val destFile = File(materialsDir, "doc_${UUID.randomUUID()}.pdf")
                var bytesWritten = 0L
                resolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            bytesWritten += read
                            if (bytesWritten > MAX_PDF_BYTES) {
                                destFile.delete()
                                return@withContext Result.failure(
                                    IllegalArgumentException("PDF exceeds the 18 MB limit for safe on-device processing.")
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: return@withContext Result.failure(IOException("Unable to open the selected PDF file."))

                if (bytesWritten == 0L) {
                    destFile.delete()
                    return@withContext Result.failure(IOException("Selected PDF file is empty."))
                }

                val pages = countPdfPages(destFile)
                Result.success(
                    ImportedDocument(
                        displayTitle = title,
                        sourceType = MaterialSourceType.PDF,
                        textContent = "PDF document imported ($pages ${if (pages == 1) "page" else "pages"}, ${formatFileSize(bytesWritten)}). Stored privately on device for grounded AI analysis.",
                        localFilePath = destFile.absolutePath,
                        mimeType = "application/pdf",
                        pageCount = pages,
                    )
                )
            } else {
                if (reportedSize > MAX_TEXT_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Text file exceeds the 2 MB limit.")
                    )
                }
                val text = resolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    if (bytes.size > MAX_TEXT_BYTES) {
                        return@withContext Result.failure(
                            IllegalArgumentException("Text file exceeds the 2 MB limit.")
                        )
                    }
                    String(bytes, Charsets.UTF_8).take(MAX_TEXT_CHARS)
                } ?: return@withContext Result.failure(IOException("Unable to read the selected text file."))

                if (text.isBlank()) {
                    return@withContext Result.failure(IllegalArgumentException("The selected file contains no readable text."))
                }

                Result.success(
                    ImportedDocument(
                        displayTitle = title,
                        sourceType = MaterialSourceType.FILE,
                        textContent = text,
                        localFilePath = null,
                        mimeType = detectedMime.ifBlank { "text/plain" },
                        pageCount = 1,
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun readLocalPdfBytes(path: String): ByteArray? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() > MAX_PDF_BYTES) return@withContext null
        runCatching { file.readBytes() }.getOrNull()
    }

    suspend fun deleteLocalFile(path: String?) = withContext(Dispatchers.IO) {
        if (path.isNullOrBlank()) return@withContext
        runCatching {
            val file = File(path)
            if (file.exists() && file.canonicalPath.startsWith(materialsDir.canonicalPath)) {
                file.delete()
            }
        }
    }

    suspend fun clearAllLocalFiles() = withContext(Dispatchers.IO) {
        runCatching {
            materialsDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun countPdfPages(file: File): Int {
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer -> renderer.pageCount }
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = "Document"
        var size = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    private fun formatFileSize(bytes: Long): String {
        return when {
            bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / (1024f * 1024f))
            bytes >= 1024 -> "${bytes / 1024} KB"
            else -> "$bytes B"
        }
    }
}
