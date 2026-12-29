package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pure-Compose textbook mathematical & chemical equation renderer.
 * - Zero WebViews, zero external CDNs, works 100% offline, instant inside LazyColumn.
 * - Supports stacked fractions (\frac), square roots with drawn vinculum (\sqrt),
 *   superscripts/subscripts (^, _), Greek letters, math/chemical operators, reaction arrows,
 *   matrices (\begin{pmatrix/bmatrix/vmatrix}), and aligned multi-line derivations.
 * - Adapts automatically to dark & light Material 3 themes and scales cleanly on all screen widths.
 */

internal sealed interface MathNode {
    data class TextRun(val text: String, val italic: Boolean = false) : MathNode
    data class RowGroup(val children: List<MathNode>) : MathNode
    data class Fraction(val numerator: MathNode, val denominator: MathNode) : MathNode
    data class Sqrt(val radicand: MathNode, val index: MathNode? = null) : MathNode
    data class Script(val base: MathNode, val sup: MathNode? = null, val sub: MathNode? = null) : MathNode
    data class Matrix(val rows: List<List<MathNode>>, val bracket: Char) : MathNode
    data class Delimited(val left: String, val body: MathNode, val right: String) : MathNode
}

private val SUPERSCRIPT_MAP = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', '−' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
    'n' to 'ⁿ', 'i' to 'ⁱ', 'x' to 'ˣ', 'y' to 'ʸ',
)

private val SUBSCRIPT_MAP = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', '−' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
    'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ', 'k' to 'ₖ',
    'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ', 'p' to 'ₚ', 'r' to 'ᵣ',
    's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ', 'v' to 'ᵥ', 'x' to 'ₓ',
)

private val LATEX_COMMANDS = mapOf(
    "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
    "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
    "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
    "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
    "pi" to "π", "rho" to "ρ", "sigma" to "σ", "tau" to "τ",
    "upsilon" to "υ", "phi" to "φ", "varphi" to "ϕ", "chi" to "χ",
    "psi" to "ψ", "omega" to "ω",
    "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
    "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
    "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
    "pm" to "±", "mp" to "∓", "times" to "×", "cdot" to "·", "div" to "÷",
    "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥",
    "neq" to "≠", "ne" to "≠", "approx" to "≈", "equiv" to "≡", "sim" to "∼",
    "propto" to "∝", "infty" to "∞", "partial" to "∂", "nabla" to "∇",
    "int" to "∫", "iint" to "∬", "oint" to "∮", "sum" to "∑", "prod" to "∏",
    "to" to "→", "rightarrow" to "→", "longrightarrow" to "⟶",
    "leftarrow" to "←", "leftrightarrow" to "↔", "rightleftharpoons" to "⇌",
    "Rightarrow" to "⇒", "Leftarrow" to "⇐", "Leftrightarrow" to "⇔",
    "implies" to "⟹", "iff" to "⟺", "uparrow" to "↑", "downarrow" to "↓",
    "in" to "∈", "notin" to "∉", "subset" to "⊂", "subseteq" to "⊆",
    "cup" to "∪", "cap" to "∩", "emptyset" to "∅", "forall" to "∀", "exists" to "∃",
    "therefore" to "∴", "because" to "∵", "angle" to "∠", "perp" to "⊥",
    "parallel" to "∥", "degree" to "°", "circ" to "°", "ell" to "ℓ",
    "hbar" to "ℏ", "ldots" to "…", "cdots" to "⋯", "dots" to "…",
    "quad" to "  ", "qquad" to "    ", "," to " ", ";" to " ", ":" to " ",
    "sin" to "sin", "cos" to "cos", "tan" to "tan", "cot" to "cot",
    "sec" to "sec", "csc" to "csc", "arcsin" to "arcsin", "arccos" to "arccos",
    "arctan" to "arctan", "log" to "log", "ln" to "ln", "exp" to "exp",
    "lim" to "lim", "max" to "max", "min" to "min", "det" to "det",
    "%" to "%", "{" to "{", "}" to "}", "_" to "_", "&" to " ",
)

/**
 * Converts inline LaTeX or ASCII math into clean readable textbook Unicode math
 * with zero raw delimiters (`\(`, `\)`, `\[`, `\]`, `$$`, `\frac`, etc.).
 */
fun formatInlineMathToUnicode(raw: String): String {
    var s = stripMathDelimiters(raw)
    // Expand \ce{...} chemical expressions gently before command cleanup
    s = s.replace(Regex("""\\ce\{([^{}]*)\}""")) { match ->
        formatChemicalInline(match.groupValues[1])
    }
    // Expand \text{...}, \mathrm{...}, \mathbf{...}, \mathit{...}, \operatorname{...}
    repeat(3) {
        s = s.replace(Regex("""\\(?:text|mathrm|mathbf|mathit|operatorname|boldsymbol)\{([^{}]*)\}""")) {
            it.groupValues[1]
        }
    }
    // Vector/accent helpers
    s = s.replace(Regex("""\\vec\{([^{}]+)\}""")) { "${it.groupValues[1]}\u20D7" }
    s = s.replace(Regex("""\\bar\{([^{}]+)\}""")) { "${it.groupValues[1]}\u0304" }
    s = s.replace(Regex("""\\hat\{([^{}]+)\}""")) { "${it.groupValues[1]}\u0302" }
    s = s.replace(Regex("""\\dot\{([^{}]+)\}""")) { "${it.groupValues[1]}\u0307" }
    // Square roots first so fractions containing \sqrt{...} have no nested braces left
    s = s.replace(Regex("""\\sqrt\[([^\]]+)\]\{([^{}]*)\}""")) { m ->
        "${toUnicodeScript(m.groupValues[1], SUPERSCRIPT_MAP)}√(${m.groupValues[2]})"
    }
    repeat(3) {
        s = s.replace(Regex("""\\sqrt\{([^{}]*)\}""")) { m ->
            val body = m.groupValues[1].trim()
            if (body.length == 1) "√$body" else "√($body)"
        }
    }
    // Plain sqrt(...) -> √(...)
    s = s.replace(Regex("""\bsqrt\(([^)]+)\)""")) { "√(${it.groupValues[1]})" }
    // Fractions for inline context: (a)/(b)
    repeat(3) {
        s = s.replace(Regex("""\\[dt]?frac\{([^{}]*)\}\{([^{}]*)\}""")) { m ->
            val num = m.groupValues[1].trim()
            val den = m.groupValues[2].trim()
            val numStr = if (num.length <= 2) num else "($num)"
            val denStr = if (den.length <= 2) den else "($den)"
            "$numStr/$denStr"
        }
    }
    // Remove \left and \right sizing directives
    s = s.replace(Regex("""\\(?:left|right|big|Big|bigg|Bigg)\s*"""), "")
    // Arrows in ASCII math
    s = s.replace("<->", "⇌").replace("<=>", "⇌").replace("=>", "⇒").replace("->", "→").replace("<-", "←")
    // Comparison operators
    s = s.replace("<=", "≤").replace(">=", "≥").replace("!=", "≠").replace("+/-", "±")
    // Replace LaTeX commands
    s = s.replace(Regex("""\\([A-Za-z]+|[,;:%{}_&])""")) { m ->
        LATEX_COMMANDS[m.groupValues[1]] ?: m.groupValues[1]
    }
    // Superscripts and subscripts: ^{...}, ^x, _{...}, _x
    s = s.replace(Regex("""\^\{([^{}]*)\}""")) { toUnicodeScript(it.groupValues[1], SUPERSCRIPT_MAP) }
    s = s.replace(Regex("""_\{([^{}]*)\}""")) { toUnicodeScript(it.groupValues[1], SUBSCRIPT_MAP) }
    s = s.replace(Regex("""\^([0-9a-zA-Z+\-−])""")) { toUnicodeScript(it.groupValues[1], SUPERSCRIPT_MAP) }
    s = s.replace(Regex("""_([0-9a-zA-Z+\-−])""")) { toUnicodeScript(it.groupValues[1], SUBSCRIPT_MAP) }
    // Chemical formula auto-subscript for obvious molecules like H2O, CO2, O2, H2SO4
    s = s.replace(Regex("""(?<=[A-Z][a-z]?)([0-9]+)(?=[A-Z(+\s→⇌=]|$)""")) { m ->
        toUnicodeScript(m.groupValues[1], SUBSCRIPT_MAP)
    }
    // Clean stray braces and extra spacing
    s = s.replace(Regex("""[{}]"""), "")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
    return s
}

private fun formatChemicalInline(expr: String): String {
    return expr
        .replace("<=>", "⇌")
        .replace("<->", "⇌")
        .replace("->", "→")
        .replace(Regex("""(?<=[A-Za-z\)])(\d+)""")) { toUnicodeScript(it.groupValues[1], SUBSCRIPT_MAP) }
        .replace(Regex("""\^(\d*[+\-])""")) { toUnicodeScript(it.groupValues[1], SUPERSCRIPT_MAP) }
        .trim()
}

internal fun stripMathDelimiters(raw: String): String {
    var s = raw.trim()
    when {
        s.startsWith("$$") && s.endsWith("$$") && s.length > 4 -> s = s.substring(2, s.length - 2)
        s.startsWith("\\[") && s.endsWith("\\]") && s.length > 4 -> s = s.substring(2, s.length - 2)
        s.startsWith("\\(") && s.endsWith("\\)") && s.length > 4 -> s = s.substring(2, s.length - 2)
        s.startsWith("$") && s.endsWith("$") && s.length > 2 -> s = s.substring(1, s.length - 1)
    }
    return s.trim()
}

private fun toUnicodeScript(text: String, table: Map<Char, Char>): String {
    val mapped = text.map { table[it] }
    return if (mapped.all { it != null }) {
        mapped.joinToString("")
    } else {
        text
    }
}

/**
 * Splits a LaTeX display expression into aligned derivation lines (for \begin{aligned} or \\ breaks).
 */
internal fun splitDisplayLines(rawLatex: String): List<String> {
    var body = stripMathDelimiters(rawLatex)
    body = body
        .replace(Regex("""\\begin\{(?:aligned|align\*?|gather\*?|cases)\}"""), "")
        .replace(Regex("""\\end\{(?:aligned|align\*?|gather\*?|cases)\}"""), "")
        .trim()

    // Don't split inside matrices!
    if (body.contains("""\begin{pmatrix}""") || body.contains("""\begin{bmatrix}""") || body.contains("""\begin{vmatrix}""")) {
        return listOf(body)
    }

    val parts = body.split(Regex("""\\\\|\n"""))
        .map { line -> line.replace("&", " ").trim() }
        .filter { it.isNotEmpty() }
    return if (parts.isEmpty()) listOf(body) else parts
}

/**
 * Detects whether a backticked or standalone line looks like an academic math/chemistry equation
 * rather than programming code.
 */
fun looksLikeEquation(text: String): Boolean {
    val t = text.trim()
    if (t.isEmpty() || t.length > 240) return false
    if (t.contains(";") || t.contains("fun ") || t.contains("val ") || t.contains("class ") ||
        t.contains("def ") || t.contains("import ") || t.contains("return ") || t.contains("println")
    ) {
        return false
    }
    val hasMathSymbols = Regex("""[=±×÷√∑∫∏∂∇ΔθλμπσΩωαβγ→⇌≤≥≠≈∝∞²³⁰¹⁴⁵⁶⁷⁸⁹₀₁₂₃₄₅₆₇₈₉]""").containsMatchIn(t)
    val hasLatex = Regex("""\\(?:frac|sqrt|alpha|beta|gamma|delta|theta|pi|sum|int|pm|times|cdot|vec|ce|begin)""").containsMatchIn(t)
    val hasSimpleFormula = Regex("""^[A-Za-z][A-Za-z0-9_]*\s*=\s*.+""").matches(t)
    val hasChemArrow = t.contains("→") || t.contains("⇌") || t.contains("->")
    return hasLatex || hasMathSymbols || hasSimpleFormula || hasChemArrow
}

internal class MathParser(private val src: String) {
    private var pos = 0

    fun parseExpression(stopAt: Set<String> = emptySet()): MathNode {
        val children = mutableListOf<MathNode>()
        while (pos < src.length) {
            if (stopAt.any { src.startsWith(it, pos) }) break
            val ch = src[pos]
            if (ch == '}') break
            val node = parseAtom() ?: break
            val withScripts = parseScripts(node)
            children.add(withScripts)
        }
        return when (children.size) {
            0 -> MathNode.TextRun("")
            1 -> children.first()
            else -> MathNode.RowGroup(children)
        }
    }

    private fun parseAtom(): MathNode? {
        skipWhitespace(keepOneSpace = true)?.let { return it }
        if (pos >= src.length) return null
        val ch = src[pos]
        return when (ch) {
            '{' -> {
                pos++
                val inner = parseExpression()
                if (pos < src.length && src[pos] == '}') pos++
                inner
            }
            '\\' -> parseCommand()
            '-' -> {
                if (pos + 1 < src.length && src[pos + 1] == '>') {
                    pos += 2
                    MathNode.TextRun(" → ")
                } else {
                    pos++
                    MathNode.TextRun("−")
                }
            }
            else -> {
                if (ch == '<' && src.startsWith("<->", pos)) {
                    pos += 3
                    MathNode.TextRun(" ⇌ ")
                } else if (ch == '=' && pos + 1 < src.length && src[pos + 1] == '>') {
                    pos += 2
                    MathNode.TextRun(" ⇒ ")
                } else {
                    pos++
                    val isVar = ch.isLetter()
                    MathNode.TextRun(ch.toString(), italic = isVar)
                }
            }
        }
    }

    private fun skipWhitespace(keepOneSpace: Boolean): MathNode.TextRun? {
        val start = pos
        while (pos < src.length && src[pos].isWhitespace()) pos++
        return if (keepOneSpace && pos > start) MathNode.TextRun(" ") else null
    }

    private fun parseCommand(): MathNode {
        pos++ // skip '\'
        if (pos >= src.length) return MathNode.TextRun("")
        val cmd = if (src[pos].isLetter()) {
            val start = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            src.substring(start, pos)
        } else {
            src[pos++].toString()
        }

        return when (cmd) {
            "frac", "dfrac", "tfrac" -> {
                val num = parseGroupOrSingle()
                val den = parseGroupOrSingle()
                MathNode.Fraction(num, den)
            }
            "sqrt" -> {
                val index = if (peekNonSpace() == '[') {
                    consumeNonSpace()
                    val idx = parseExpression(stopAt = setOf("]"))
                    if (pos < src.length && src[pos] == ']') pos++
                    idx
                } else null
                val body = parseGroupOrSingle()
                MathNode.Sqrt(body, index)
            }
            "text", "mathrm", "mathbf", "operatorname", "boldsymbol" -> {
                val raw = readBracedRaw()
                MathNode.TextRun(raw, italic = false)
            }
            "ce" -> {
                val raw = readBracedRaw()
                MathNode.TextRun(formatChemicalInline(raw), italic = false)
            }
            "vec" -> {
                val base = parseGroupOrSingle()
                MathNode.TextRun("${flattenPlain(base)}\u20D7", italic = true)
            }
            "bar" -> {
                val base = parseGroupOrSingle()
                MathNode.TextRun("${flattenPlain(base)}\u0304", italic = true)
            }
            "hat" -> {
                val base = parseGroupOrSingle()
                MathNode.TextRun("${flattenPlain(base)}\u0302", italic = true)
            }
            "left" -> {
                skipWhitespace(false)
                val delim = readDelimiter()
                val body = parseExpression(stopAt = setOf("\\right"))
                val rightDelim = if (src.startsWith("\\right", pos)) {
                    pos += "\\right".length
                    skipWhitespace(false)
                    readDelimiter()
                } else ""
                MathNode.Delimited(delim, body, rightDelim)
            }
            "right", "big", "Big", "bigg", "Bigg" -> MathNode.TextRun("")
            "begin" -> {
                val env = readBracedRaw().trim()
                if (env == "pmatrix" || env == "bmatrix" || env == "vmatrix" || env == "matrix") {
                    val endTag = "\\end{$env}"
                    val endIdx = src.indexOf(endTag, pos)
                    val content = if (endIdx >= 0) src.substring(pos, endIdx) else src.substring(pos)
                    pos = if (endIdx >= 0) endIdx + endTag.length else src.length
                    val rows = content.split("\\\\")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { rowStr ->
                            rowStr.split("&").map { cell -> MathParser(cell.trim()).parseExpression() }
                        }
                    val bracket = when (env) {
                        "pmatrix" -> '('
                        "bmatrix" -> '['
                        "vmatrix" -> '|'
                        else -> ' '
                    }
                    MathNode.Matrix(rows, bracket)
                } else {
                    MathNode.TextRun("")
                }
            }
            "end" -> {
                readBracedRaw()
                MathNode.TextRun("")
            }
            else -> {
                val mapped = LATEX_COMMANDS[cmd]
                if (mapped != null) {
                    val spaced = cmd in setOf(
                        "pm", "mp", "times", "cdot", "div", "leq", "le", "geq", "ge",
                        "neq", "ne", "approx", "equiv", "propto", "to", "rightarrow",
                        "longrightarrow", "leftarrow", "leftrightarrow", "rightleftharpoons",
                        "Rightarrow", "Leftarrow", "Leftrightarrow", "implies", "iff",
                    )
                    MathNode.TextRun(if (spaced) " $mapped " else mapped, italic = false)
                } else {
                    MathNode.TextRun(cmd, italic = false)
                }
            }
        }
    }

    private fun parseScripts(base: MathNode): MathNode {
        var sup: MathNode? = null
        var sub: MathNode? = null
        while (pos < src.length) {
            val ch = src[pos]
            if (ch == '^') {
                pos++
                sup = parseGroupOrSingle()
            } else if (ch == '_') {
                pos++
                sub = parseGroupOrSingle()
            } else break
        }
        return if (sup == null && sub == null) base else MathNode.Script(base, sup, sub)
    }

    private fun parseGroupOrSingle(): MathNode {
        skipWhitespace(false)
        if (pos >= src.length) return MathNode.TextRun("")
        return if (src[pos] == '{') {
            pos++
            val node = parseExpression()
            if (pos < src.length && src[pos] == '}') pos++
            node
        } else {
            parseAtom() ?: MathNode.TextRun("")
        }
    }

    private fun readBracedRaw(): String {
        skipWhitespace(false)
        if (pos >= src.length || src[pos] != '{') return ""
        pos++
        var depth = 1
        val start = pos
        while (pos < src.length && depth > 0) {
            when (src[pos]) {
                '{' -> depth++
                '}' -> depth--
            }
            if (depth > 0) pos++
        }
        val text = src.substring(start, pos)
        if (pos < src.length && src[pos] == '}') pos++
        return text
    }

    private fun readDelimiter(): String {
        if (pos >= src.length) return ""
        return when {
            src.startsWith("\\{", pos) -> { pos += 2; "{" }
            src.startsWith("\\}", pos) -> { pos += 2; "}" }
            src[pos] == '.' -> { pos++; "" }
            else -> src[pos++].toString()
        }
    }

    private fun peekNonSpace(): Char? {
        var p = pos
        while (p < src.length && src[p].isWhitespace()) p++
        return src.getOrNull(p)
    }

    private fun consumeNonSpace(): Char? {
        while (pos < src.length && src[pos].isWhitespace()) pos++
        return if (pos < src.length) src[pos++] else null
    }

    private fun flattenPlain(node: MathNode): String = when (node) {
        is MathNode.TextRun -> node.text
        is MathNode.RowGroup -> node.children.joinToString("") { flattenPlain(it) }
        else -> ""
    }
}

/**
 * Styled textbook display-equation card with horizontal scroll for wide derivations.
 */
@Composable
fun DisplayMathBlock(
    latexOrEquation: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val lines = remember(latexOrEquation) { splitDisplayLines(latexOrEquation) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                lines.forEach { line ->
                    val parsed = remember(line) { MathParser(line).parseExpression() }
                    MathNodeView(
                        node = parsed,
                        color = textColor,
                        fontSize = 16.5.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun MathNodeView(
    node: MathNode,
    color: Color,
    fontSize: TextUnit,
) {
    val scaledSmall = (fontSize.value * 0.72f).coerceAtLeast(10f).sp
    when (node) {
        is MathNode.TextRun -> {
            if (node.text.isNotEmpty()) {
                Text(
                    text = node.text,
                    color = color,
                    fontSize = fontSize,
                    fontFamily = FontFamily.Serif,
                    fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = FontWeight.Medium,
                    softWrap = false,
                )
            }
        }
        is MathNode.RowGroup -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                node.children.forEach { child ->
                    MathNodeView(child, color, fontSize)
                }
            }
        }
        is MathNode.Fraction -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .padding(horizontal = 3.dp),
            ) {
                Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)) {
                    MathNodeView(node.numerator, color, (fontSize.value * 0.88f).coerceAtLeast(11f).sp)
                }
                HorizontalDivider(
                    modifier = Modifier.fillMaxWidth(),
                    thickness = 1.25.dp,
                    color = color.copy(alpha = 0.88f),
                )
                Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)) {
                    MathNodeView(node.denominator, color, (fontSize.value * 0.88f).coerceAtLeast(11f).sp)
                }
            }
        }
        is MathNode.Sqrt -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 1.dp),
            ) {
                if (node.index != null) {
                    Box(modifier = Modifier.padding(bottom = 8.dp)) {
                        MathNodeView(node.index, color, (fontSize.value * 0.62f).coerceAtLeast(9f).sp)
                    }
                }
                Text(
                    text = "√",
                    color = color,
                    fontSize = (fontSize.value * 1.15f).sp,
                    fontFamily = FontFamily.Serif,
                    softWrap = false,
                )
                Box(
                    modifier = Modifier
                        .drawBehind {
                            drawLine(
                                color = color,
                                start = Offset(0f, 1.dp.toPx()),
                                end = Offset(size.width, 1.dp.toPx()),
                                strokeWidth = 1.25.dp.toPx(),
                            )
                        }
                        .padding(top = 2.dp, start = 2.dp, end = 3.dp),
                ) {
                    MathNodeView(node.radicand, color, fontSize)
                }
            }
        }
        is MathNode.Script -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MathNodeView(node.base, color, fontSize)
                if (node.sup != null && node.sub != null) {
                    Column(verticalArrangement = Arrangement.spacedBy((-3).dp)) {
                        MathNodeView(node.sup, color, scaledSmall)
                        MathNodeView(node.sub, color, scaledSmall)
                    }
                } else if (node.sup != null) {
                    Box(modifier = Modifier.padding(bottom = (fontSize.value * 0.45f).dp)) {
                        MathNodeView(node.sup, color, scaledSmall)
                    }
                } else if (node.sub != null) {
                    Box(modifier = Modifier.padding(top = (fontSize.value * 0.35f).dp)) {
                        MathNodeView(node.sub, color, scaledSmall)
                    }
                }
            }
        }
        is MathNode.Delimited -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (node.left.isNotEmpty()) {
                    Text(
                        text = node.left,
                        color = color,
                        fontSize = (fontSize.value * 1.2f).sp,
                        fontFamily = FontFamily.Serif,
                    )
                }
                MathNodeView(node.body, color, fontSize)
                if (node.right.isNotEmpty()) {
                    Text(
                        text = node.right,
                        color = color,
                        fontSize = (fontSize.value * 1.2f).sp,
                        fontFamily = FontFamily.Serif,
                    )
                }
            }
        }
        is MathNode.Matrix -> {
            val leftWall = node.bracket == '[' || node.bracket == '|' || node.bracket == '('
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(IntrinsicSize.Min).padding(horizontal = 4.dp),
            ) {
                if (leftWall) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(6.dp)
                            .drawBehind {
                                val sw = 1.5.dp.toPx()
                                if (node.bracket == '(') {
                                    drawLine(color, Offset(size.width, 2f), Offset(2f, size.height * 0.25f), sw)
                                    drawLine(color, Offset(2f, size.height * 0.25f), Offset(2f, size.height * 0.75f), sw)
                                    drawLine(color, Offset(2f, size.height * 0.75f), Offset(size.width, size.height - 2f), sw)
                                } else {
                                    drawLine(color, Offset(2f, 0f), Offset(2f, size.height), sw)
                                    if (node.bracket == '[') {
                                        drawLine(color, Offset(2f, 0f), Offset(size.width, 0f), sw)
                                        drawLine(color, Offset(2f, size.height), Offset(size.width, size.height), sw)
                                    }
                                }
                            },
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    node.rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            row.forEach { cell ->
                                Box(modifier = Modifier.widthIn(min = 18.dp), contentAlignment = Alignment.Center) {
                                    MathNodeView(cell, color, fontSize)
                                }
                            }
                        }
                    }
                }
                if (leftWall) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(6.dp)
                            .drawBehind {
                                val sw = 1.5.dp.toPx()
                                val r = size.width - 2f
                                if (node.bracket == '(') {
                                    drawLine(color, Offset(0f, 2f), Offset(r, size.height * 0.25f), sw)
                                    drawLine(color, Offset(r, size.height * 0.25f), Offset(r, size.height * 0.75f), sw)
                                    drawLine(color, Offset(r, size.height * 0.75f), Offset(0f, size.height - 2f), sw)
                                } else {
                                    drawLine(color, Offset(r, 0f), Offset(r, size.height), sw)
                                    if (node.bracket == '[') {
                                        drawLine(color, Offset(0f, 0f), Offset(r, 0f), sw)
                                        drawLine(color, Offset(0f, size.height), Offset(r, size.height), sw)
                                    }
                                }
                            },
                    )
                }
            }
        }
    }
}
