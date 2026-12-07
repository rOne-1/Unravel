package com.unravel.core.designsystem.theme

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UnravelSyntaxThemeTest {

    @Test
    fun `toOpaqueColor forces full 0xFF alpha on 24-bit RGB ints`() {
        val rawRgbValues = listOf(
            0x000000, // black with 0x00 alpha
            0xFFFFFF, // white with 0x00 alpha
            0x9D4EDD, // ElectricVioletBright without alpha byte
            0xFF4365, // CoralFlame without alpha byte
            0x00F5A0, // NeonMint without alpha byte
            0x00F0F4F8 // TextPrimary with 0x00 alpha
        )
        for (rgb in rawRgbValues) {
            val color = UnravelSyntaxTheme.toOpaqueColor(rgb)
            assertEquals(1.0f, color.alpha, "toOpaqueColor(0x${rgb.toString(16)}) must have alpha == 1.0f")
        }
        assertEquals(ElectricVioletBright, UnravelSyntaxTheme.toOpaqueColor(0x009D4EDD))
        assertEquals(CoralFlame, UnravelSyntaxTheme.toOpaqueColor(0x00FF4365))
        assertEquals(NeonMint, UnravelSyntaxTheme.toOpaqueColor(0x0000F5A0))
    }

    @Test
    fun `palette colors for every SyntaxTokenCategory are strictly opaque`() {
        val palette = UnravelSyntaxTheme.defaultPalette
        for (category in SyntaxTokenCategory.entries) {
            val color = palette.colorFor(category)
            assertEquals(1.0f, color.alpha, "Category $category must have alpha == 1.0f")
        }
    }

    @Test
    fun `Kotlin signature highlights every keyword, identifier, and punctuation with alpha 1_0f`() {
        val snippet = "fun insert(root: Node?, value: Int): Node { if (value < root.value) return root }"
        val annotated = UnravelSyntaxHighlighter.highlightKotlinLine(snippet)

        assertEquals(snippet, annotated.text)
        assertTrue(annotated.spanStyles.isNotEmpty())

        // Every single span style MUST have alpha == 1.0f (eliminates DEFECT-BETA-005 invisible tokens)
        for (range in annotated.spanStyles) {
            assertEquals(
                1.0f,
                range.item.color.alpha,
                "Span '${snippet.substring(range.start, range.end)}' had non-opaque alpha ${range.item.color.alpha}"
            )
        }

        // Verify distinct semantic colors for keywords, operators, and punctuation
        val palette = UnravelSyntaxTheme.defaultPalette
        val funSpan = annotated.spanStyles.first { snippet.substring(it.start, it.end) == "fun" }
        assertEquals(palette.keyword, funSpan.item.color)

        val ltSpan = annotated.spanStyles.first { snippet.substring(it.start, it.end) == "<" }
        assertEquals(palette.operator, ltSpan.item.color)

        val parenSpan = annotated.spanStyles.first { snippet.substring(it.start, it.end) == "(" }
        assertEquals(palette.punctuation, parenSpan.item.color)
    }

    @Test
    fun `Plain Logic line highlights step numbers, keywords, and arrows with alpha 1_0f`() {
        val line = "3. If arr[mid] < target, discard left half -> set low = mid + 1"
        val annotated = UnravelSyntaxHighlighter.highlightPlainLogicLine(line)

        assertEquals(line, annotated.text)
        assertTrue(annotated.spanStyles.isNotEmpty())

        val palette = UnravelSyntaxTheme.defaultPalette
        for (range in annotated.spanStyles) {
            assertEquals(1.0f, range.item.color.alpha)
        }

        val ifSpan = annotated.spanStyles.first { line.substring(it.start, it.end) == "If" }
        assertEquals(palette.keyword, ifSpan.item.color)

        val arrowSpan = annotated.spanStyles.first { line.substring(it.start, it.end) == "->" }
        assertEquals(palette.operator, arrowSpan.item.color)

        val numSpan = annotated.spanStyles.first { line.substring(it.start, it.end) == "3" }
        assertEquals(palette.literal, numSpan.item.color)
    }
}
