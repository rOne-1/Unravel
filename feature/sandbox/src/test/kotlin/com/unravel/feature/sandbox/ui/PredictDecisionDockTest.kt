package com.unravel.feature.sandbox.ui

import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.RotationDirection
import com.unravel.feature.sandbox.engine.AlgorithmCatalog
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class PredictDecisionDockTest {

    @Test
    @DisplayName("WP-76: PredictChoiceBuilder generates explicit Swap vs Keep Order pills and marks correct option")
    fun testBubbleSortPredictChoices() {
        val frames = AlgorithmCatalog.generateFrames(AlgorithmId.BUBBLE_SORT, InputPreset.REVERSED)
        val swapFrame = frames.first { it.expectedUserAction is ExpectedAction.SwapIndices }
        val choices = PredictChoiceBuilder.buildChoices(swapFrame)

        assertEquals(2, choices.size)
        assertTrue(choices.any { it.label.contains("Swap") && it.isExpectedCorrect })
        assertTrue(choices.any { it.label.contains("Keep Order") && !it.isExpectedCorrect })
    }

    @Test
    @DisplayName("WP-76: PredictChoiceBuilder generates Rotate Right vs Rotate Left pills for AVL rotations")
    fun testAvlRotatePredictChoices() {
        val frames = AlgorithmCatalog.generateFrames(AlgorithmId.AVL_ROTATIONS, variantId = "avl_ll_right")
        val rotFrame = frames.first { it.expectedUserAction is ExpectedAction.RotateSubtree }
        val expected = rotFrame.expectedUserAction as ExpectedAction.RotateSubtree
        val choices = PredictChoiceBuilder.buildChoices(rotFrame)

        assertEquals(2, choices.size)
        assertEquals(RotationDirection.RIGHT, expected.direction)
        assertTrue(choices.any { it.label.contains("Right") && it.isExpectedCorrect })
        assertTrue(choices.any { it.label.contains("Left") && !it.isExpectedCorrect })
    }
}
