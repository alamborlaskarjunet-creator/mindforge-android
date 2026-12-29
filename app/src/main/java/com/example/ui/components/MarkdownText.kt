package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily

internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Numbered(val prefix: String, val text: String) : MarkdownBlock
    data class DisplayMath(val latex: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Callout(val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

internal fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val lines = markdown.lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0
    while (i < lines.size) {
        val raw = lines[i]
        val trimmed = raw.trim()
        when {
            trimmed.isEmpty() -> i++

            // Multi-line or single-line $$ ... $$ display math
            trimmed.startsWith("$$") -> {
                if (trimmed.length > 4 && trimmed.endsWith("$$")) {
                    blocks.add(MarkdownBlock.DisplayMath(trimmed))
                    i++
                } else {
                    val buf = StringBuilder(trimmed).append('\n')
                    i++
                    while (i < lines.size) {
                        val next = lines[i]
                        buf.append(next).append('\n')
                        i++
                        if (next.trim().endsWith("$$")) break
                    }
                    blocks.add(MarkdownBlock.DisplayMath(buf.toString().trim()))
                }
            }

            // Multi-line or single-line \[ ... \] display math
            trimmed.startsWith("\\[") -> {
                if (trimmed.length > 4 && trimmed.endsWith("\\]")) {
                    blocks.add(MarkdownBlock.DisplayMath(trimmed))
                    i++
                } else {
                    val buf = StringBuilder(trimmed).append('\n')
                    i++
                    while (i < lines.size) {
                        val next = lines[i]
                        buf.append(next).append('\n')
                        i++
                        if (next.trim().endsWith("\\]")) break
                    }
                    blocks.add(MarkdownBlock.DisplayMath(buf.toString().trim()))
                }
            }

            // Raw \begin{...} ... \end{...} block without outer delimiters
            trimmed.startsWith("\\begin{") -> {
                val envMatch = Regex("""^\\begin\{([a-zA-Z*]+)\}""").find(trimmed)
                val endTag = envMatch?.let { "\\end{${it.groupValues[1]}}" }
                val buf = StringBuilder(trimmed).append('\n')
                i++
                if (endTag != null && !trimmed.contains(endTag)) {
                    while (i < lines.size) {
                        val next = lines[i]
                        buf.append(next).append('\n')
                        i++
                        if (next.contains(endTag)) break
                    }
                }
                blocks.add(MarkdownBlock.DisplayMath(buf.toString().trim()))
            }

            // Fenced code blocks — route pure math/chemistry fences to DisplayMath instead of code!
            trimmed.startsWith("```") -> {
                val lang = trimmed.removePrefix("```").trim().lowercase()
                val buf = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    buf.append(lines[i]).append('\n')
                    i++
                }
                if (i < lines.size) i++ // consume closing ```
                val body = buf.toString().trimEnd()
                if (body.isNotBlank()) {
                    val isExplicitMath = lang in setOf("math", "latex", "tex", "equation", "formula", "chem")
                    val isCodeLang = lang in setOf(
                        "python", "py", "java", "kotlin", "kt", "javascript", "js",
                        "typescript", "ts", "c", "cpp", "c++", "sql", "json", "xml",
                        "html", "css", "bash", "sh", "yaml", "swift", "go", "rust",
                    )
                    if (isExplicitMath || (!isCodeLang && body.lines().all { looksLikeEquation(it) || it.isBlank() })) {
                        blocks.add(MarkdownBlock.DisplayMath(body))
                    } else {
                        blocks.add(MarkdownBlock.CodeBlock(lang, body))
                    }
                }
            }

            trimmed.startsWith("### ") -> {
                blocks.add(MarkdownBlock.Heading(3, trimmed.removePrefix("### ")))
                i++
            }
            trimmed.startsWith("## ") -> {
                blocks.add(MarkdownBlock.Heading(2, trimmed.removePrefix("## ")))
                i++
            }
            trimmed.startsWith("# ") -> {
                blocks.add(MarkdownBlock.Heading(1, trimmed.removePrefix("# ")))
                i++
            }

            trimmed.contains("[AI Note]") || trimmed.contains("[Additional Explanation]") -> {
                blocks.add(MarkdownBlock.Callout(trimmed))
                i++
            }

            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                blocks.add(MarkdownBlock.Bullet(trimmed.drop(2)))
                i++
            }

            Regex("""^\d+\.\s+""").containsMatchIn(trimmed) -> {
                val match = Regex("""^(\d+\.)\s+(.*)$""").find(trimmed)
                if (match != null) {
                    blocks.add(MarkdownBlock.Numbered(match.groupValues[1], match.groupValues[2]))
                } else {
                    blocks.add(MarkdownBlock.Paragraph(trimmed))
                }
                i++
            }

            // Standalone backticked equation -> render as textbook math block, NOT code!
            trimmed.startsWith("`") && trimmed.endsWith("`") && trimmed.length > 2 &&
                looksLikeEquation(trimmed.removeSurrounding("`")) -> {
                blocks.add(MarkdownBlock.DisplayMath(trimmed.removeSurrounding("`")))
                i++
            }

            trimmed.startsWith("`") && trimmed.endsWith("`") && trimmed.length > 2 -> {
                blocks.add(MarkdownBlock.CodeBlock("", trimmed.removeSurrounding("`")))
                i++
            }

            else -> {
                blocks.add(MarkdownBlock.Paragraph(raw.trimEnd()))
                i++
            }
        }
    }
    return blocks
}

/**
 * Lightweight, selectable academic Markdown + textbook equation renderer for ForgeNotes and AI Tutor.
 * Never renders ordinary math/chemistry equations inside ugly programming code blocks or raw LaTeX delimiters.
 */
@Composable
fun FormattedStudyText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    selectable: Boolean = true,
) {
    val content: @Composable () -> Unit = {
        val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
        val codeBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        val accent = MaterialTheme.colorScheme.primary
        val aiNoteBg = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
        val aiNoteColor = MaterialTheme.colorScheme.secondary

        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> Text(
                        text = parseInlineStyles(block.text, accent, codeBg),
                        style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall
                            2 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            else -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        },
                        color = if (block.level == 2) accent else textColor,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    is MarkdownBlock.Callout -> Text(
                        text = parseInlineStyles(block.text, aiNoteColor, aiNoteBg),
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(aiNoteBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    is MarkdownBlock.Bullet -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                        )
                        Text(
                            text = parseInlineStyles(block.text, accent, codeBg),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    is MarkdownBlock.Numbered -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = block.prefix,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                        )
                        Text(
                            text = parseInlineStyles(block.text, accent, codeBg),
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    is MarkdownBlock.DisplayMath -> DisplayMathBlock(
                        latexOrEquation = block.latex,
                        textColor = textColor,
                        accentColor = accent,
                    )
                    is MarkdownBlock.CodeBlock -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(codeBg)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.5.sp,
                            ),
                            color = accent,
                        )
                    }
                    is MarkdownBlock.Paragraph -> Text(
                        text = parseInlineStyles(block.text, accent, codeBg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor,
                    )
                }
            }
        }
    }
    if (selectable) {
        SelectionContainer { content() }
    } else {
        content()
    }
}

internal fun parseInlineStyles(text: String, accent: Color, codeBg: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                // Bold **...**
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(parseInlineMathOnly(text.substring(i + 2, end), accent))
                        pop()
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }
                // Inline LaTeX \( ... \)
                text.startsWith("\\(", i) -> {
                    val end = text.indexOf("\\)", i + 2)
                    if (end != -1) {
                        val rendered = formatInlineMathToUnicode(text.substring(i + 2, end))
                        pushStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Medium,
                                color = accent,
                            )
                        )
                        append(rendered)
                        pop()
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }
                // Inline LaTeX $ ... $ (ignore $$ handled at block level or currency like "$5")
                text[i] == '$' && !text.startsWith("$$", i) -> {
                    val end = text.indexOf('$', i + 1)
                    val candidate = if (end != -1) text.substring(i + 1, end) else ""
                    val looksCurrency = candidate.isNotEmpty() && candidate.all { it.isDigit() || it == '.' || it == ',' }
                    if (end != -1 && candidate.isNotBlank() && !looksCurrency && !candidate.startsWith(" ")) {
                        val rendered = formatInlineMathToUnicode(candidate)
                        pushStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Serif,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Medium,
                                color = accent,
                            )
                        )
                        append(rendered)
                        pop()
                        i = end + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                // Backtick span — format equations as textbook serif math, real code as monospace!
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end != -1) {
                        val inner = text.substring(i + 1, end)
                        if (looksLikeEquation(inner)) {
                            pushStyle(
                                SpanStyle(
                                    fontFamily = FontFamily.Serif,
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Medium,
                                    color = accent,
                                )
                            )
                            append(formatInlineMathToUnicode(inner))
                            pop()
                        } else {
                            pushStyle(
                                SpanStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = accent,
                                    background = codeBg,
                                    fontSize = 12.5.sp,
                                )
                            )
                            append(" $inner ")
                            pop()
                        }
                        i = end + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                else -> {
                    append(text[i]); i++
                }
            }
        }
    }
}

private fun parseInlineMathOnly(text: String, accent: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("\\(", i) -> {
                    val end = text.indexOf("\\)", i + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, color = accent))
                        append(formatInlineMathToUnicode(text.substring(i + 2, end)))
                        pop()
                        i = end + 2
                    } else {
                        append(text[i]); i++
                    }
                }
                text[i] == '$' && !text.startsWith("$$", i) -> {
                    val end = text.indexOf('$', i + 1)
                    if (end != -1 && end > i + 1) {
                        pushStyle(SpanStyle(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, color = accent))
                        append(formatInlineMathToUnicode(text.substring(i + 1, end)))
                        pop()
                        i = end + 1
                    } else {
                        append(text[i]); i++
                    }
                }
                else -> {
                    append(text[i]); i++
                }
            }
        }
    }
}

@Composable
fun HighlightedText(
    text: String,
    query: String,
    modifier: Modifier = Modifier,
    highlightColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    maxLines: Int = 2,
) {
    val annotated = remember(text, query, highlightColor) {
        if (query.isBlank()) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                append(text)
                val lowerText = text.lowercase()
                val lowerQuery = query.trim().lowercase()
                var start = 0
                while (lowerQuery.isNotEmpty()) {
                    val idx = lowerText.indexOf(lowerQuery, start)
                    if (idx < 0) break
                    addStyle(
                        style = SpanStyle(
                            background = highlightColor,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        start = idx,
                        end = idx + lowerQuery.length,
                    )
                    start = idx + lowerQuery.length
                }
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodySmall,
        color = textColor,
        maxLines = maxLines,
        modifier = modifier,
    )
}
