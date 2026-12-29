package com.example.data.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DocumentExporter {

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun readFromClipboard(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val item = cm.primaryClip?.getItemAt(0) ?: return null
        return item.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
    }

    fun shareText(context: Context, title: String, text: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title\n\n$text\n\n— Shared via Aevyra")
        }
        val chooser = Intent.createChooser(sendIntent, "Share via Aevyra")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun writePlainText(context: Context, uri: Uri, title: String, body: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val content = buildString {
                        appendLine(title)
                        appendLine("=".repeat(title.length.coerceIn(12, 48)))
                        appendLine("Exported from Aevyra — Understand More. Achieve Further.")
                        appendLine()
                        appendLine(body)
                    }
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: return@withContext Result.failure(IOException("Unable to open destination file."))
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Generates a clean, multi-page A4 PDF with Aevyra header, readable typography, wrapped body
     * lines, headings, margins, and footer page numbers.
     */
    suspend fun writePdf(
        context: Context,
        uri: Uri,
        title: String,
        subtitle: String,
        body: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        try {
            val pageWidth = 595 // A4 width in pt
            val pageHeight = 842 // A4 height in pt
            val margin = 44f
            val contentWidth = pageWidth - margin * 2

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 18f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2563EB")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 10.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1D4ED8")
                textSize = 12.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 10.8f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 8.5f
            }
            val rulePaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 0.8f
            }

            val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date())
            val lines = body.lines()

            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = margin

            fun drawFooter() {
                canvas.drawLine(margin, pageHeight - 38f, pageWidth - margin, pageHeight - 38f, rulePaint)
                canvas.drawText("Aevyra • Understand More. Achieve Further.", margin, pageHeight - 24f, footerPaint)
                val pageLabel = "Page $pageNum"
                val w = footerPaint.measureText(pageLabel)
                canvas.drawText(pageLabel, pageWidth - margin - w, pageHeight - 24f, footerPaint)
            }

            fun newPage() {
                drawFooter()
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = margin
            }

            // Cover / Title block on page 1
            canvas.drawText("AEVYRA STUDY DOCUMENT", margin, y + 10f, brandPaint)
            y += 28f
            for (titleLine in wrapText(title, headerPaint, contentWidth)) {
                canvas.drawText(titleLine, margin, y, headerPaint)
                y += 22f
            }
            canvas.drawText("$subtitle • Exported $dateStr", margin, y, subPaint)
            y += 12f
            canvas.drawLine(margin, y, pageWidth - margin, y, rulePaint)
            y += 20f

            for (raw in lines) {
                val trimmed = raw.trimEnd()
                if (trimmed.isBlank()) {
                    y += 8f
                    if (y > pageHeight - 58f) newPage()
                    continue
                }
                val isHeading = trimmed.startsWith("#")
                val cleaned = trimmed
                    .removePrefix("### ").removePrefix("## ").removePrefix("# ")
                    .replace("**", "")
                    .replace("`", "")
                    .let { if (it.startsWith("- ") || it.startsWith("* ")) "•  ${it.drop(2)}" else it }

                val paint = if (isHeading) headingPaint else bodyPaint
                val lineHeight = if (isHeading) 18f else 15.5f
                if (isHeading) y += 6f

                for (wrapped in wrapText(cleaned, paint, contentWidth)) {
                    if (y > pageHeight - 58f) newPage()
                    canvas.drawText(wrapped, margin, y, paint)
                    y += lineHeight
                }
            }

            drawFooter()
            pdf.finishPage(page)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                pdf.writeTo(out)
            } ?: return@withContext Result.failure(IOException("Unable to open PDF output stream."))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            pdf.close()
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isEmpty()) return listOf("")
        val words = text.split(" ")
        val result = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current.clear()
                current.append(candidate)
            } else {
                if (current.isNotEmpty()) result.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }
}
