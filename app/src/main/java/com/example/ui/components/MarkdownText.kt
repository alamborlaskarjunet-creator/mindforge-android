package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * Lightweight, selectable academic Markdown renderer for ForgeNotes and AI Tutor responses.
 * Supports native Android text selection (long-press, Select All, Copy).
 */
@Composable
fun FormattedStudyText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    selectable: Boolean = true,
) {
    val content: @Composable () -> Unit = {
        val lines = remember(markdown) { markdown.lines() }
        val codeBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        val accent = MaterialTheme.colorScheme.primary
        val aiNoteBg = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
        val aiNoteColor = MaterialTheme.colorScheme.secondary

        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            lines.forEach { rawLine ->
                val line = rawLine.trimEnd()
                when {
                    line.isBlank() -> Unit
                    line.startsWith("### ") -> Text(
                        text = parseInlineStyles(line.removePrefix("### "), accent, codeBg),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    line.startsWith("## ") -> Text(
                        text = parseInlineStyles(line.removePrefix("## "), accent, codeBg),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    line.startsWith("# ") -> Text(
                        text = parseInlineStyles(line.removePrefix("# "), accent, codeBg),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    line.startsWith("```") -> Unit
                    line.contains("[AI Note]") -> Text(
                        text = parseInlineStyles(line, aiNoteColor, aiNoteBg),
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(aiNoteBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                        val bulletBody = line.trimStart().drop(2)
                        Row(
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
                                text = parseInlineStyles(bulletBody, accent, codeBg),
                                style = MaterialTheme.typography.bodyMedium,
                                color = textColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    line.startsWith("`") && line.endsWith("`") && line.length > 2 -> {
                        Text(
                            text = line.removeSurrounding("`"),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                            ),
                            color = accent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(codeBg)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    else -> Text(
                        text = parseInlineStyles(line, accent, codeBg),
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

private fun parseInlineStyles(text: String, accent: Color, codeBg: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(text.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end != -1) {
                        pushStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = accent,
                                background = codeBg,
                                fontSize = 12.5.sp,
                            )
                        )
                        append(" ${text.substring(i + 1, end)} ")
                        pop()
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                else -> {
                    append(text[i])
                    i++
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
