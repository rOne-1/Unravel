package com.unravel.core.engine.generator

import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * WP-82 Contract Verification Suite (FINDING-S6-01, FINDING-S6-02):
 * Enforces spoiler-free PREDICT checkpoints, BST leaf-slot SelectBranch alignment,
 * and pre-pop Graph/Grid frontier integrity across all 14 algorithms and all variants.
 */
@OptIn(ExperimentalUuidApi::class)
class PredictCheckpointIntegrityTest {

    private val forbiddenSpoilerWatchKeys = setOf("branch", "action", "swapped", "direction", "rotate")

    @Test
    @DisplayName("WP-82: BST and AVL decision frames use SelectBranch or RotateSubtree (never KeepAndAdvance) and emit leaf-slot SelectBranch")
    fun testTreeDecisionFramesUseBranchOrRotateOnly() {
        var bstLeafSlotBranches = 0

        for (algoId in listOf(AlgorithmId.BST_OPERATIONS, AlgorithmId.AVL_ROTATIONS)) {
            val blueprint = AlgorithmBlueprintRegistry.getBlueprint(algoId)
            for (variant in blueprint.variants) {
                val frames = runGenerator(algoId, variant.variantId)
                for (frame in frames) {
                    val action = frame.expectedUserAction ?: continue
                    val ctx = "$algoId/${variant.variantId} step=${frame.stepIndex}"
                    assertTrue(
                        action is ExpectedAction.SelectBranch || action is ExpectedAction.RotateSubtree,
                        "$ctx: Tree decision frame emitted $action instead of SelectBranch/RotateSubtree"
                    )
                    if (algoId == AlgorithmId.BST_OPERATIONS && action is ExpectedAction.SelectBranch) {
                        if (action.targetNodeId.endsWith(":LEFT") || action.targetNodeId.endsWith(":RIGHT")) {
                            bstLeafSlotBranches++
                        }
                    }
                }
            }
        }

        assertTrue(
            bstLeafSlotBranches > 0,
            "BST_OPERATIONS insert must emit SelectBranch(\"\$currId:LEFT|RIGHT\") on leaf attachment steps"
        )
    }

    @Test
    @DisplayName("WP-82: Graph/Grid ExpandFrontierNode frames keep vertexId in frontierIds and excluded from visitedIds/shortestPathIds")
    fun testGraphExpandFrontierFramesArePrePop() {
        var totalGraphCheckpoints = 0

        for (algoId in listOf(AlgorithmId.GRAPH_BFS_DFS, AlgorithmId.DIJKSTRA_ASTAR)) {
            val blueprint = AlgorithmBlueprintRegistry.getBlueprint(algoId)
            for (variant in blueprint.variants) {
                val frames = runGenerator(algoId, variant.variantId)
                for (frame in frames) {
                    val action = frame.expectedUserAction as? ExpectedAction.ExpandFrontierNode ?: continue
                    totalGraphCheckpoints++
                    val ctx = "$algoId/${variant.variantId} step=${frame.stepIndex}"
                    val gridState = frame.structureState as VisualStructureState.SpatialGridGraphState

                    assertTrue(
                        action.vertexId in gridState.frontierIds,
                        "$ctx: Expected vertexId ${action.vertexId} must still be in frontierIds before pop"
                    )
                    assertFalse(
                        action.vertexId in gridState.visitedIds,
                        "$ctx: Expected vertexId ${action.vertexId} must NOT already be in visitedIds before pop"
                    )
                    assertFalse(
                        action.vertexId in gridState.shortestPathIds,
                        "$ctx: Expected vertexId ${action.vertexId} must NOT be pre-highlighted in shortestPathIds before pop"
                    )
                }
            }
        }

        assertTrue(totalGraphCheckpoints > 0, "Graph generators must emit ExpandFrontierNode checkpoints")
    }

    @Test
    @DisplayName("WP-82: Zero decision frames across all 14 algorithms and variants expose spoiler VariableWatch keys")
    fun testZeroSpoilerVariableWatchesOnAllDecisionFrames() {
        var totalDecisionFrames = 0

        for (algoId in AlgorithmId.entries) {
            val blueprint = AlgorithmBlueprintRegistry.getBlueprint(algoId)
            for (variant in blueprint.variants) {
                val frames = runGenerator(algoId, variant.variantId)
                for (frame in frames) {
                    if (frame.expectedUserAction == null) continue
                    totalDecisionFrames++
                    val ctx = "$algoId/${variant.variantId} step=${frame.stepIndex}"
                    for (watch in frame.codeSync.variableWatches) {
                        assertFalse(
                            watch.name.lowercase() in forbiddenSpoilerWatchKeys,
                            "$ctx: Decision frame leaked spoiler VariableWatch('${watch.name}' = '${watch.displayValue}')"
                        )
                    }
                }
            }
        }

        assertTrue(totalDecisionFrames > 0, "Curriculum must emit decision checkpoints across algorithms")
    }

    private fun runGenerator(
        algorithmId: AlgorithmId,
        variantId: String
    ): ImmutableList<AlgorithmFrame> {
        val arrayState = InputPresetGenerator.generateInitialState(
            preset = InputPreset.RANDOM,
            size = 8,
            seed = 42L
        )
        return when (algorithmId) {
            AlgorithmId.TWO_POINTERS -> TwoPointersGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.SLIDING_WINDOW -> SlidingWindowGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.BINARY_SEARCH -> BinarySearchGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.BUBBLE_SORT -> BubbleSortGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.INSERTION_SORT -> InsertionSortGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.MERGE_SORT -> MergeSortGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.QUICK_SORT -> QuickSortGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.LINKED_LIST_REVERSAL -> {
                val linked = InputPresetGenerator.generateLinkedListState(listOf(10, 20, 30, 40, 50))
                LinkedListReversalGenerator().generateFrames(linked, variantId)
            }
            AlgorithmId.FLOYD_CYCLE -> {
                val linked = InputPresetGenerator.generateLinkedListState(listOf(10, 20, 30, 40, 50), cycleEntryIndex = 2)
                FloydCycleGenerator().generateFrames(linked, variantId)
            }
            AlgorithmId.STACK_QUEUE_LIFO_FIFO -> {
                val linked = InputPresetGenerator.generateLinkedListState(listOf(10, 20, 30))
                StackQueueGenerator().generateFrames(linked, variantId)
            }
            AlgorithmId.BST_OPERATIONS -> {
                val tree = VisualStructureState.HierarchyTreeState(
                    nodes = listOf(50, 30, 70, 20, 40, 60, 80).map { TreeNode(id = Uuid.random(), value = it) }.toImmutableList()
                )
                BstOperationsGenerator().generateFrames(tree, variantId)
            }
            AlgorithmId.AVL_ROTATIONS -> {
                val tree = VisualStructureState.HierarchyTreeState(
                    nodes = listOf(30, 20, 10).map { TreeNode(id = Uuid.random(), value = it) }.toImmutableList()
                )
                AvlRotationsGenerator().generateFrames(tree, variantId)
            }
            AlgorithmId.GRAPH_BFS_DFS -> {
                val grid = GraphLayoutEngine.layoutGrid(rows = 4, cols = 4, obstacles = setOf(1 to 1, 2 to 2))
                GraphBfsDfsGenerator().generateFrames(grid, variantId)
            }
            AlgorithmId.DIJKSTRA_ASTAR -> {
                val grid = GraphLayoutEngine.layoutGrid(rows = 4, cols = 4, obstacles = setOf(1 to 1, 2 to 2))
                DijkstraAStarGenerator().generateFrames(grid, variantId)
            }
        }
    }
}
