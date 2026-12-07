package com.unravel.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/**
 * Semantic token category for Unravel syntax highlighting (SP-2 / JC-41).
 */
enum class SyntaxTokenCategory {
    KEYWORD,
    OPERATOR,
    LITERAL,
    IDENTIFIER,
    PUNCTUATION,
    COMMENT
}

/**
 * Unravel dark-first syntax palette mapped strictly onto canonical `:core:design-system` tokens.
 * Every color carries mandatory opaque alpha (`alpha == 1.0f`) to eliminate DEFECT-BETA-005.
 */
@Immutable
data class UnravelSyntaxPalette(
    val keyword: Color = ElectricVioletBright,
    val operator: Color = CoralFlame,
    val literal: Color = NeonMint,
    val identifier: Color = TextPrimary,
    val punctuation: Color = TextPrimary,
    val comment: Color = TextTelemetry
) {
    fun colorFor(category: SyntaxTokenCategory): Color = when (category) {
        SyntaxTokenCategory.KEYWORD -> keyword
        SyntaxTokenCategory.OPERATOR -> operator
        SyntaxTokenCategory.LITERAL -> literal
        SyntaxTokenCategory.IDENTIFIER -> identifier
        SyntaxTokenCategory.PUNCTUATION -> punctuation
        SyntaxTokenCategory.COMMENT -> comment
    }
}

/**
 * Canonical syntax theme and opaque-alpha RGB converter for Unravel (`DEFECT-BETA-005` / `JC-41`).
 */
object UnravelSyntaxTheme {
    val defaultPalette: UnravelSyntaxPalette = UnravelSyntaxPalette()

    /**
     * Converts any 24-bit RGB integer (`0x00RRGGBB`, such as `dev.snipme.highlights.model.ColorHighlight.rgb`)
     * or 32-bit ARGB integer into a guaranteed 100% opaque Compose [Color] (`0xFFRRGGBB`, `alpha == 1.0f`).
     */
    fun toOpaqueColor(rgb: Int): Color {
        val opaqueArgb = (rgb.toLong() and 0x00FFFFFFL) or 0xFF000000L
        return Color(opaqueArgb)
    }
}

/**
 * Deterministic, zero-stock-theme syntax highlighter for both `KOTLIN` and `PLAIN_LOGIC` lines.
 * Guarantees `alpha == 1.0f` on every styled span and preserves all punctuation & operators.
 */
object UnravelSyntaxHighlighter {

    private val kotlinKeywords = setOf(
        "fun", "val", "var", "if", "else", "while", "for", "in", "until", "downTo",
        "return", "when", "break", "continue", "is", "as", "class", "data", "object",
        "private", "override", "sealed", "interface", "enum", "import", "package"
    )

    private val kotlinLiterals = setOf("true", "false", "null")

    private val plainLogicKeywords = setOf(
        "If", "if", "While", "while", "For", "for", "Repeat", "Else", "else",
        "Return", "return", "Start", "Begin", "Enter", "Finish", "Complete",
        "PUSH", "POP", "ENQUEUE", "DEQUEUE", "LEFT", "RIGHT", "FOUND", "NOT",
        "BFS", "DFS", "LIFO", "FIFO", "LL", "RR", "LR", "RL", "INF", "null"
    )

    private val multiCharOperators = listOf("==", "!=", "<=", ">=", "->", "&&", "||", "++", "--", "+=", "-=", "?:", "..")
    private val singleCharOperators = setOf('<', '>', '=', '+', '-', '*', '/', '%', '!')
    private val punctuationChars = setOf('(', ')', '{', '}', '[', ']', ',', ':', ';', '.', '?')

    fun highlightLines(
        lines: List<String>,
        isKotlin: Boolean,
        palette: UnravelSyntaxPalette = UnravelSyntaxTheme.defaultPalette
    ): List<AnnotatedString> = lines.map { line ->
        if (isKotlin) highlightKotlinLine(line, palette) else highlightPlainLogicLine(line, palette)
    }

    fun highlightKotlinLine(
        line: String,
        palette: UnravelSyntaxPalette = UnravelSyntaxTheme.defaultPalette
    ): AnnotatedString = tokenizeLine(line, isKotlin = true, palette = palette)

    fun highlightPlainLogicLine(
        line: String,
        palette: UnravelSyntaxPalette = UnravelSyntaxTheme.defaultPalette
    ): AnnotatedString = tokenizeLine(line, isKotlin = false, palette = palette)

    private fun tokenizeLine(
        line: String,
        isKotlin: Boolean,
        palette: UnravelSyntaxPalette
    ): AnnotatedString = buildAnnotatedString {
        append(line)
        val n = line.length
        var i = 0
        while (i < n) {
            val ch = line[i]

            // 1. Line comment (// ...)
            if (ch == '/' && i + 1 < n && line[i + 1] == '/') {
                addStyle(SpanStyle(color = palette.comment), i, n)
                break
            }

            // 2. String literal ("...")
            if (ch == '"') {
                var end = i + 1
                while (end < n && line[end] != '"') {
                    if (line[end] == '\\' && end + 1 < n) end += 2 else end++
                }
                val literalEnd = if (end < n) end + 1 else n
                addStyle(SpanStyle(color = palette.literal), i, literalEnd)
                i = literalEnd
                continue
            }

            // 3. Whitespace
            if (ch.isWhitespace()) {
                i++
                continue
            }

            // 4. Multi-character operators
            val matchedMulti = multiCharOperators.firstOrNull { op ->
                i + op.length <= n && line.regionMatches(i, op, 0, op.length)
            }
            if (matchedMulti != null) {
                addStyle(SpanStyle(color = palette.operator, fontWeight = FontWeight.SemiBold), i, i + matchedMulti.length)
                i += matchedMulti.length
                continue
            }

            // 5. Numeric literal
            if (ch.isDigit()) {
                var end = i + 1
                while (end < n && (line[end].isDigit() || line[end] == '_')) end++
                addStyle(SpanStyle(color = palette.literal), i, end)
                i = end
                continue
            }

            // 6. Identifier / keyword
            if (ch.isLetter() || ch == '_') {
                var end = i + 1
                while (end < n && (line[end].isLetterOrDigit() || line[end] == '_')) end++
                val word = line.substring(i, end)
                val style = when {
                    isKotlin && word in kotlinKeywords ->
                        SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)
                    isKotlin && word in kotlinLiterals ->
                        SpanStyle(color = palette.literal, fontWeight = FontWeight.Medium)
                    !isKotlin && word in plainLogicKeywords ->
                        SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)
                    else ->
                        SpanStyle(color = palette.identifier)
                }
                addStyle(style, i, end)
                i = end
                continue
            }

            // 7. Single-char operator
            if (ch in singleCharOperators) {
                addStyle(SpanStyle(color = palette.operator, fontWeight = FontWeight.SemiBold), i, i + 1)
                i++
                continue
            }

            // 8. Punctuation & fallback
            val color = if (ch in punctuationChars) palette.punctuation else palette.identifier
            addStyle(SpanStyle(color = color), i, i + 1)
            i++
        }
    }
}
