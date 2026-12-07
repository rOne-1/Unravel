package com.unravel.feature.sandbox.ui

import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.RotationDirection
import com.unravel.core.engine.model.VisualStructureState
import com.unravel.core.engine.validator.ChallengeValidator
import com.unravel.core.engine.validator.ValidationResult
import com.unravel.feature.sandbox.engine.AlgorithmCatalog
import com.unravel.feature.sandbox.model.SandboxMode
import com.unravel.feature.sandbox.model.SandboxUiState
import com.unravel.feature.sandbox.resolveGridCellPredictVertexId
import com.unravel.feature.sandbox.shouldSuppressPredictCallouts
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class PredictDecisionDockTest {

    @Test
    @DisplayName("WP-76: PredictChoiceBuilder generates explicit Swap vs Keep Order pills and marks correct option")
    fun testBubbleSortPredictChoices() {
        val frames = AlgorithmCatalog.generateFrames(AlgorithmId.BUBBLE_SORT, InputPreset.REVERSED)
        val swapFrame = frames.first { it.expectedUserAction is ExpectedAction.SwapIndices }
        val choices = PredictChoiceBuilder.buildChoices(AlgorithmId.BUBBLE_SORT, swapFrame)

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
        val choices = PredictChoiceBuilder.buildChoices(AlgorithmId.AVL_ROTATIONS, rotFrame)

        assertEquals(2, choices.size)
        assertEquals(RotationDirection.RIGHT, expected.direction)
        assertTrue(choices.any { it.label.contains("Right") && it.isExpectedCorrect })
        assertTrue(choices.any { it.label.contains("Left") && !it.isExpectedCorrect })
    }

    @Test
    @DisplayName("WP-84: PREDICT suppresses canvas callouts on unrevealed decision frames and restores them on hint or LEARN")
    fun testPredictCalloutSpoilerSuppression() {
        val frames = AlgorithmCatalog.generateFrames(AlgorithmId.BUBBLE_SORT, InputPreset.REVERSED)
        val decisionIdx = frames.indexOfFirst { it.expectedUserAction != null }
        val passiveIdx = frames.indexOfFirst { it.expectedUserAction == null }

        val predictDecision = SandboxUiState(
            algorithmId = AlgorithmId.BUBBLE_SORT,
            frames = frames,
            currentFrame = frames[decisionIdx],
            currentFrameIndex = decisionIdx,
            sandboxMode = SandboxMode.CHALLENGE_BE_THE_ALGO,
            isHintRevealed = false
        )
        assertTrue(shouldSuppressPredictCallouts(predictDecision))
        assertFalse(shouldSuppressPredictCallouts(predictDecision.copy(isHintRevealed = true)))
        assertFalse(shouldSuppressPredictCallouts(predictDecision.copy(sandboxMode = SandboxMode.PLAYBACK)))
        assertFalse(shouldSuppressPredictCallouts(predictDecision.copy(currentFrame = frames[passiveIdx], currentFrameIndex = passiveIdx)))
    }

    @Test
    @DisplayName("WP-84: 2D Grid cell tap resolves (row, col) to vertex UUID and passes ChallengeValidator")
    fun testGridCellTapResolvesVertexUuidForPredictValidation() {
        val frames = AlgorithmCatalog.generateFrames(AlgorithmId.DIJKSTRA_ASTAR, variantId = "astar_manhattan")
        val decisionFrame = frames.first { it.expectedUserAction is ExpectedAction.ExpandFrontierNode }
        val expected = decisionFrame.expectedUserAction as ExpectedAction.ExpandFrontierNode
        val grid = decisionFrame.structureState as VisualStructureState.SpatialGridGraphState
        val targetVertex = grid.vertices.first { it.id.toString() == expected.vertexId }

        val resolvedId = resolveGridCellPredictVertexId(grid, targetVertex.gridRow, targetVertex.gridCol)
        assertEquals(expected.vertexId, resolvedId)

        val validation = ChallengeValidator.validateAction(
            currentFrame = decisionFrame,
            userAction = ExpectedAction.ExpandFrontierNode(resolvedId)
        )
        assertTrue(validation is ValidationResult.Valid, "Direct grid cell tap must pass ChallengeValidator")
    }

    @Test
    @DisplayName("WP-84: BST leaf slots show Attach Left/Right, Binary Search shows Target Matched, and Graph offers competing frontier distractor")
    fun testContextAwareLabelsAndCompetingFrontierChoices() {
        // 1. BST leaf attachment SelectBranch("$id:LEFT|RIGHT")
        val bstFrames = AlgorithmCatalog.generateFrames(AlgorithmId.BST_OPERATIONS, variantId = "bst_insert")
        val leafFrame = bstFrames.first {
            val act = it.expectedUserAction as? ExpectedAction.SelectBranch
            act != null && (act.targetNodeId.endsWith(":LEFT") || act.targetNodeId.endsWith(":RIGHT"))
        }
        val bstChoices = PredictChoiceBuilder.buildChoices(AlgorithmId.BST_OPERATIONS, leafFrame)
        assertEquals(2, bstChoices.size)
        assertTrue(bstChoices.any { it.label.contains("Attach Left") })
        assertTrue(bstChoices.any { it.label.contains("Attach Right") })
        assertTrue(bstChoices.none { it.label.contains("Swap") })

        // 2. Binary Search KeepAndAdvance
        val bsFrames = AlgorithmCatalog.generateFrames(AlgorithmId.BINARY_SEARCH, variantId = "bs_present")
        val foundFrame = bsFrames.first { it.expectedUserAction == ExpectedAction.KeepAndAdvance }
        val bsChoices = PredictChoiceBuilder.buildChoices(AlgorithmId.BINARY_SEARCH, foundFrame)
        assertTrue(bsChoices.any { it.label.contains("Target Matched") && it.isExpectedCorrect })
        assertTrue(bsChoices.none { it.label.contains("Swap") })

        // 3. Dijkstra/A* competing frontier distractor when frontierIds.size >= 2
        val graphFrames = AlgorithmCatalog.generateFrames(AlgorithmId.DIJKSTRA_ASTAR, variantId = "astar_manhattan")
        val multiFrontierFrame = graphFrames.first {
            val act = it.expectedUserAction as? ExpectedAction.ExpandFrontierNode
            val st = it.structureState as? VisualStructureState.SpatialGridGraphState
            act != null && st != null && st.frontierIds.size >= 2
        }
        val graphChoices = PredictChoiceBuilder.buildChoices(AlgorithmId.DIJKSTRA_ASTAR, multiFrontierFrame)
        assertEquals(2, graphChoices.size)
        assertTrue(graphChoices.all { it.action is ExpectedAction.ExpandFrontierNode }, "Both pills should offer real frontier cells")
        assertTrue(graphChoices.count { it.isExpectedCorrect } == 1)
    }
}
