package com.unravel.feature.sandbox.ui

import com.unravel.core.designsystem.theme.UnravelSyntaxHighlighter
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.CodeLanguageMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class SynchronizedCodeXRaySheetTest {

    @Test
    @DisplayName("WP-72: UnravelSyntaxHighlighter parses Kotlin & Plain Logic with 100% opaque alpha (fixes DEFECT-BETA-005)")
    fun testSyntaxHighlightingParsing() {
        val codeSpec = AlgorithmBlueprintRegistry.getCodeSpec(AlgorithmId.BINARY_SEARCH)

        val kotlinStyled = UnravelSyntaxHighlighter.highlightLines(codeSpec.kotlinCodeLines, isKotlin = true)
        val plainStyled = UnravelSyntaxHighlighter.highlightLines(codeSpec.plainLogicLines, isKotlin = false)

        assertFalse(kotlinStyled.isEmpty())
        assertFalse(plainStyled.isEmpty())

        for (line in kotlinStyled + plainStyled) {
            assertTrue(line.spanStyles.isNotEmpty(), "Every non-empty line must emit opaque token spans")
            for (span in line.spanStyles) {
                assertEquals(1.0f, span.item.color.alpha, "Token '${line.text.substring(span.start, span.end)}' must be 100% opaque")
            }
        }
    }

    @Test
    @DisplayName("WP-72: Active line index maps cleanly for both PLAIN_LOGIC and KOTLIN modes")
    fun testActiveLineMapping() {
        val spec = AlgorithmBlueprintRegistry.getCodeSpec(AlgorithmId.TWO_POINTERS)
        val plainIdx = LiveCodeTraceHelper.resolveActiveLineIndex(
            languageMode = CodeLanguageMode.PLAIN_LOGIC,
            plainLineIndex = 3,
            kotlinLineIndex = 4,
            lineCount = spec.plainLogicLines.size
        )
        val kotlinIdx = LiveCodeTraceHelper.resolveActiveLineIndex(
            languageMode = CodeLanguageMode.KOTLIN,
            plainLineIndex = 3,
            kotlinLineIndex = 4,
            lineCount = spec.kotlinCodeLines.size
        )
        assertEquals(3, plainIdx)
        assertEquals(4, kotlinIdx)
    }

    @Test
    @DisplayName("WP-72: Collapsed 1-line peek extracts trimmed active executing line text")
    fun testCollapsedOneLinePeek() {
        val spec = AlgorithmBlueprintRegistry.getCodeSpec(AlgorithmId.BST_OPERATIONS, "bst_insert")
        val plainPeek = LiveCodeTraceHelper.resolvePeekLineText(spec.plainLogicLines, activeLineIndex1Based = 3)
        val kotlinPeek = LiveCodeTraceHelper.resolvePeekLineText(spec.kotlinCodeLines, activeLineIndex1Based = 3)

        assertTrue(plainPeek.isNotBlank())
        assertTrue(kotlinPeek.contains("<"), "Kotlin peek must preserve comparison operator '<'")
    }
}
