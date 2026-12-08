package com.unravel.feature.sandbox.engine

import com.unravel.core.engine.generator.AvlRotationsGenerator
import com.unravel.core.engine.generator.BinarySearchGenerator
import com.unravel.core.engine.generator.BstOperationsGenerator
import com.unravel.core.engine.generator.BubbleSortGenerator
import com.unravel.core.engine.generator.DijkstraAStarGenerator
import com.unravel.core.engine.generator.FloydCycleGenerator
import com.unravel.core.engine.generator.GraphBfsDfsGenerator
import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.generator.InputPresetGenerator
import com.unravel.core.engine.generator.InsertionSortGenerator
import com.unravel.core.engine.generator.LinkedListReversalGenerator
import com.unravel.core.engine.generator.MergeSortGenerator
import com.unravel.core.engine.generator.QuickSortGenerator
import com.unravel.core.engine.generator.SlidingWindowGenerator
import com.unravel.core.engine.generator.StackQueueGenerator
import com.unravel.core.engine.generator.TwoPointersGenerator
import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Registry dispatching deterministic sequence generation for all 14 curriculum algorithms
 * and their selectable sub-variants.
 *
 * Code snippets are sourced exclusively from [AlgorithmBlueprintRegistry] in `:core:dsa-engine` (SP-3).
 */
@OptIn(ExperimentalUuidApi::class)
object AlgorithmCatalog {

    /**
     * Generates deterministic sequence frames for an [algorithmId], [preset], and optional [variantId].
     */
    fun generateFrames(
        algorithmId: AlgorithmId,
        preset: InputPreset = InputPreset.RANDOM,
        arraySize: Int = 10,
        seed: Long? = 42L,
        variantId: String? = null,
        lens: ExperienceLens = ExperienceLens.EVERYDAY
    ): ImmutableList<AlgorithmFrame> {
        val effectiveVariant = AlgorithmBlueprintRegistry.getBlueprint(algorithmId).variantOrDefault(variantId).variantId
        val (generator, initialState) = createGeneratorAndState(algorithmId, preset, arraySize, seed)
        @Suppress("UNCHECKED_CAST")
        val typedGenerator = generator as AlgorithmGenerator<VisualStructureState>
        return typedGenerator.generateFrames(initialState, effectiveVariant, lens)
    }

    /**
     * Generates algorithm frames starting from an explicit custom visual structure state.
     */
    fun generateFramesWithCustomState(
        algorithmId: AlgorithmId,
        initialState: VisualStructureState,
        variantId: String? = null,
        lens: ExperienceLens = ExperienceLens.EVERYDAY
    ): ImmutableList<AlgorithmFrame> {
        val effectiveVariant = AlgorithmBlueprintRegistry.getBlueprint(algorithmId).variantOrDefault(variantId).variantId
        val generator = createGenerator(algorithmId)
        @Suppress("UNCHECKED_CAST")
        val typedGenerator = generator as AlgorithmGenerator<VisualStructureState>
        return typedGenerator.generateFrames(initialState, effectiveVariant, lens)
    }

    fun createGenerator(algorithmId: AlgorithmId): AlgorithmGenerator<*> {
        return when (algorithmId) {
            AlgorithmId.TWO_POINTERS -> TwoPointersGenerator()
            AlgorithmId.SLIDING_WINDOW -> SlidingWindowGenerator()
            AlgorithmId.BINARY_SEARCH -> BinarySearchGenerator()
            AlgorithmId.BUBBLE_SORT -> BubbleSortGenerator()
            AlgorithmId.INSERTION_SORT -> InsertionSortGenerator()
            AlgorithmId.MERGE_SORT -> MergeSortGenerator()
            AlgorithmId.QUICK_SORT -> QuickSortGenerator()
            AlgorithmId.LINKED_LIST_REVERSAL -> LinkedListReversalGenerator()
            AlgorithmId.FLOYD_CYCLE -> FloydCycleGenerator()
            AlgorithmId.STACK_QUEUE_LIFO_FIFO -> StackQueueGenerator()
            AlgorithmId.BST_OPERATIONS -> BstOperationsGenerator()
            AlgorithmId.AVL_ROTATIONS -> AvlRotationsGenerator()
            AlgorithmId.GRAPH_BFS_DFS -> GraphBfsDfsGenerator(useDfs = false)
            AlgorithmId.DIJKSTRA_ASTAR -> DijkstraAStarGenerator(useAStar = true)
        }
    }

    private fun createGeneratorAndState(
        algorithmId: AlgorithmId,
        preset: InputPreset,
        arraySize: Int,
        seed: Long?
    ): Pair<AlgorithmGenerator<*>, VisualStructureState> {
        val generator = createGenerator(algorithmId)
        val initialState = when (algorithmId) {
            AlgorithmId.TWO_POINTERS -> InputPresetGenerator.generateInitialState(preset, size = arraySize, seed = seed)
            AlgorithmId.SLIDING_WINDOW -> InputPresetGenerator.generateInitialState(preset, size = arraySize, seed = seed)
            AlgorithmId.BINARY_SEARCH -> InputPresetGenerator.generateInitialState(
                if (preset == InputPreset.REVERSED) InputPreset.RANDOM else preset,
                size = arraySize,
                seed = seed
            )
            AlgorithmId.BUBBLE_SORT -> InputPresetGenerator.generateInitialState(preset, size = arraySize, seed = seed)
            AlgorithmId.INSERTION_SORT -> InputPresetGenerator.generateInitialState(preset, size = arraySize, seed = seed)
            AlgorithmId.MERGE_SORT -> InputPresetGenerator.generateInitialState(preset, size = arraySize, seed = seed)
            AlgorithmId.QUICK_SORT -> InputPresetGenerator.generateInitialState(preset, size = arraySize, seed = seed)
            AlgorithmId.LINKED_LIST_REVERSAL -> {
                val values = when (preset) {
                    InputPreset.REVERSED -> listOf(60, 48, 36, 24, 12)
                    InputPreset.DUPLICATES -> listOf(20, 40, 20, 60, 40)
                    else -> listOf(12, 24, 36, 48, 60)
                }
                InputPresetGenerator.generateLinkedListState(values)
            }
            AlgorithmId.FLOYD_CYCLE -> {
                val values = listOf(10, 20, 30, 40, 50, 60, 70)
                val entryIdx = when (preset) {
                    InputPreset.REVERSED -> null // No cycle (acyclic tail)
                    InputPreset.NEARLY_SORTED -> 1 // Early cycle
                    InputPreset.DUPLICATES -> 5 // Late cycle
                    InputPreset.RANDOM -> 3
                }
                InputPresetGenerator.generateLinkedListState(values, cycleEntryIndex = entryIdx)
            }
            AlgorithmId.STACK_QUEUE_LIFO_FIFO -> InputPresetGenerator.generateLinkedListState(listOf(5, 15, 25, 35))
            AlgorithmId.BST_OPERATIONS -> {
                val values = when (preset) {
                    InputPreset.NEARLY_SORTED -> listOf(10, 20, 30, 40, 50, 60) // Skewed O(n) worst case
                    InputPreset.REVERSED -> listOf(50, 20, 40, 30, 70, 60) // Zig-zag
                    else -> listOf(50, 30, 70, 20, 40, 60, 80) // Balanced
                }
                VisualStructureState.HierarchyTreeState(
                    nodes = values.map { TreeNode(id = Uuid.random(), value = it) }.toImmutableList(),
                    showBalanceMetrics = false
                )
            }
            AlgorithmId.AVL_ROTATIONS -> {
                val values = when (preset) {
                    InputPreset.NEARLY_SORTED -> listOf(10, 20, 30, 40, 50, 60)
                    InputPreset.REVERSED -> listOf(60, 50, 40, 30, 20, 10)
                    else -> listOf(10, 20, 30, 40, 50, 25)
                }
                VisualStructureState.HierarchyTreeState(
                    nodes = values.map { TreeNode(id = Uuid.random(), value = it) }.toImmutableList(),
                    showBalanceMetrics = true
                )
            }
            AlgorithmId.GRAPH_BFS_DFS -> {
                val obstacles = when (preset) {
                    InputPreset.NEARLY_SORTED -> emptySet() // Open field
                    InputPreset.REVERSED -> setOf(Pair(0, 2), Pair(1, 2), Pair(2, 2)) // Blocked wall
                    else -> setOf(Pair(1, 1), Pair(1, 2))
                }
                GraphLayoutEngine.layoutGrid(rows = 3, cols = 4, obstacles = obstacles)
            }
            AlgorithmId.DIJKSTRA_ASTAR -> {
                val base = when (preset) {
                    InputPreset.NEARLY_SORTED -> GraphLayoutEngine.layoutGrid(rows = 4, cols = 4, obstacles = emptySet())
                    InputPreset.REVERSED -> GraphLayoutEngine.layoutGrid(
                        rows = 4, cols = 4,
                        obstacles = setOf(Pair(1, 1), Pair(1, 2), Pair(2, 2), Pair(3, 1))
                    )
                    InputPreset.DUPLICATES -> {
                        val open = GraphLayoutEngine.layoutGrid(rows = 4, cols = 4, obstacles = emptySet())
                        val weightedVertices = open.vertices.map { v ->
                            if (v.gridRow in 1..2 && v.gridCol in 1..2) v.copy(weight = 3) else v
                        }.toImmutableList()
                        open.copy(vertices = weightedVertices)
                    }
                    InputPreset.RANDOM -> GraphLayoutEngine.layoutGrid(
                        rows = 4, cols = 4,
                        obstacles = setOf(Pair(1, 1), Pair(2, 2))
                    )
                }
                base
            }
        }
        return Pair(generator, initialState)
    }
}
