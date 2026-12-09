package com.unravel.feature.racemode.engine

import androidx.compose.runtime.Immutable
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
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.EverydayHumanLensMapper
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.SandboxCategory
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Educational head-to-head algorithm matchup specification (WP-79 variant-aware).
 */
@Immutable
data class RaceMatchup(
    val id: String,
    val title: String,
    val category: SandboxCategory,
    val algorithmA: AlgorithmId,
    val algorithmB: AlgorithmId,
    val description: String,
    val labelA: String = algorithmA.title,
    val labelB: String = algorithmB.title,
    val defaultPreset: InputPreset = InputPreset.RANDOM,
    val useAStarA: Boolean = false,
    val useAStarB: Boolean = true,
    val useDfsA: Boolean = false,
    val useDfsB: Boolean = true
)

/**
 * Pure causal divergence summarizer explaining WHY one algorithm outperformed the other (WP-79).
 */
object RaceDivergenceSummarizer {
    fun summarize(
        matchupId: String,
        labelA: String,
        labelB: String,
        stepsA: Int,
        stepsB: Int,
        cmpA: Int,
        cmpB: Int,
        inputPreset: InputPreset
    ): String {
        val presetName = when (inputPreset) {
            InputPreset.RANDOM -> "Random"
            InputPreset.NEARLY_SORTED -> "Nearly Sorted"
            InputPreset.REVERSED -> "Reversed"
            InputPreset.DUPLICATES -> "Duplicate-Heavy"
        }
        return when (matchupId) {
            "dijkstra_vs_astar" ->
                "A* finished in $stepsB steps vs. Dijkstra's $stepsA steps by steering directly toward Goal G with Manhattan heuristic h(n) instead of expanding uniformly."
            "bfs_vs_dfs" ->
                "BFS explored layer-by-layer ($stepsA steps) to guarantee shortest hop count, whereas DFS plunged depth-first ($stepsB steps) down one corridor before backtracking."
            "bfs_vs_dijkstra" ->
                "BFS ($stepsA steps) treats every step equally, while A*/Dijkstra ($stepsB steps) prioritizes lower-cost paths using priority relaxation."
            "bst_vs_avl" ->
                "AVL ($stepsB steps) applies rotations whenever |BF| > 1 to preserve O(log n) height, while raw BST ($stepsA steps) lets skewed chains grow unchecked."
            "linked_reversal_vs_floyd" ->
                "$labelA completed in $stepsA steps mutating next-pointers in-place, while $labelB completed in $stepsB steps using O(1) fast/slow pointers."
            "two_pointers_vs_binary_search" ->
                "$labelB halved the search range in $stepsB steps ($cmpB cmp) vs. $labelA's linear scan of $stepsA steps ($cmpA cmp)."
            else -> {
                val fasterLabel = if (stepsB <= stepsA) labelB else labelA
                val slowerLabel = if (stepsB <= stepsA) labelA else labelB
                val fasterSteps = minOf(stepsA, stepsB)
                val slowerSteps = maxOf(stepsA, stepsB)
                val fasterCmp = if (stepsB <= stepsA) cmpB else cmpA
                val slowerCmp = if (stepsB <= stepsA) cmpA else cmpB
                "$fasterLabel outperformed $slowerLabel on $presetName data ($fasterSteps vs. $slowerSteps steps; $fasterCmp vs. $slowerCmp comparisons) due to lower asymptotic work."
            }
        }
    }
}

/**
 * Registry providing standardized race matchups and shared-dataset frame generation.
 */
object RaceAlgorithmCatalog {

    val MATCHUPS: ImmutableList<RaceMatchup> = persistentListOf(
        RaceMatchup(
            id = "bubble_vs_quick",
            title = "Bubble Sort vs QuickSort",
            category = SandboxCategory.ARRAY_POINTER,
            algorithmA = AlgorithmId.BUBBLE_SORT,
            algorithmB = AlgorithmId.QUICK_SORT,
            description = "O(n²) Quadratic vs O(n log n) Divide & Conquer"
        ),
        RaceMatchup(
            id = "insertion_vs_merge",
            title = "Insertion Sort vs Merge Sort",
            category = SandboxCategory.ARRAY_POINTER,
            algorithmA = AlgorithmId.INSERTION_SORT,
            algorithmB = AlgorithmId.MERGE_SORT,
            description = "Adaptive Linear vs Stable O(n log n)"
        ),
        RaceMatchup(
            id = "two_pointers_vs_binary_search",
            title = "Two Pointers vs Binary Search",
            category = SandboxCategory.ARRAY_POINTER,
            algorithmA = AlgorithmId.TWO_POINTERS,
            algorithmB = AlgorithmId.BINARY_SEARCH,
            description = "O(n) Converging Bounds vs O(log n) Halving"
        ),
        RaceMatchup(
            id = "linked_reversal_vs_floyd",
            title = "Reversal vs Floyd's Cycle",
            category = SandboxCategory.LINKED_STACK_QUEUE,
            algorithmA = AlgorithmId.LINKED_LIST_REVERSAL,
            algorithmB = AlgorithmId.FLOYD_CYCLE,
            description = "In-Place Pointer Swap vs Fast & Slow Runner"
        ),
        RaceMatchup(
            id = "bst_vs_avl",
            title = "Binary Search Tree vs AVL Tree",
            category = SandboxCategory.HIERARCHICAL_TREE,
            algorithmA = AlgorithmId.BST_OPERATIONS,
            algorithmB = AlgorithmId.AVL_ROTATIONS,
            description = "Unbalanced Insertion vs Height-Balanced Rotations"
        ),
        RaceMatchup(
            id = "bfs_vs_dijkstra",
            title = "BFS Traversal vs Dijkstra / A*",
            category = SandboxCategory.SPATIAL_GRID_GRAPH,
            algorithmA = AlgorithmId.GRAPH_BFS_DFS,
            algorithmB = AlgorithmId.DIJKSTRA_ASTAR,
            description = "Unweighted Wavefront vs Cost-Directed Search",
            labelA = "BFS",
            labelB = "A* Search",
            useDfsA = false,
            useAStarB = true
        ),
        RaceMatchup(
            id = "dijkstra_vs_astar",
            title = "Dijkstra vs A*",
            category = SandboxCategory.SPATIAL_GRID_GRAPH,
            algorithmA = AlgorithmId.DIJKSTRA_ASTAR,
            algorithmB = AlgorithmId.DIJKSTRA_ASTAR,
            description = "Uniform Cost Wavefront vs Manhattan Heuristic Guidance",
            labelA = "Dijkstra",
            labelB = "A* Search",
            useAStarA = false,
            useAStarB = true
        ),
        RaceMatchup(
            id = "bfs_vs_dfs",
            title = "BFS vs DFS",
            category = SandboxCategory.SPATIAL_GRID_GRAPH,
            algorithmA = AlgorithmId.GRAPH_BFS_DFS,
            algorithmB = AlgorithmId.GRAPH_BFS_DFS,
            description = "Queue Layer Wavefront vs Stack Deep Plunge",
            labelA = "BFS (Queue)",
            labelB = "DFS (Stack)",
            useDfsA = false,
            useDfsB = true
        )
    )

    fun getMatchupById(id: String): RaceMatchup {
        return MATCHUPS.firstOrNull { it.id == id } ?: MATCHUPS.first()
    }

    fun getMatchupsByCategory(category: SandboxCategory): List<RaceMatchup> {
        return MATCHUPS.filter { it.category == category }
    }

    /**
     * Variant-aware matchup frame generator (WP-79).
     */
    fun generateMatchupFrames(
        matchup: RaceMatchup,
        inputPreset: InputPreset = matchup.defaultPreset,
        seed: Long = 42L,
        arraySize: Int = 10,
        lens: ExperienceLens = ExperienceLens.EVERYDAY
    ): Pair<ImmutableList<AlgorithmFrame>, ImmutableList<AlgorithmFrame>> {
        val rawPair = when (matchup.category) {
            SandboxCategory.ARRAY_POINTER -> {
                val sharedInitialState = InputPresetGenerator.generateInitialState(
                    preset = inputPreset,
                    size = arraySize,
                    seed = seed
                )
                val framesA = generateArrayFrames(matchup.algorithmA, sharedInitialState)
                val framesB = generateArrayFrames(matchup.algorithmB, sharedInitialState)
                Pair(framesA, framesB)
            }
            SandboxCategory.LINKED_STACK_QUEUE -> {
                val sharedListState = InputPresetGenerator.generateLinkedListState(
                    listOf(10, 25, 40, 55, 70, 85),
                    cycleEntryIndex = if (matchup.algorithmB == AlgorithmId.FLOYD_CYCLE) 2 else null
                )
                val framesA = generateLinkedFrames(matchup.algorithmA, sharedListState)
                val framesB = generateLinkedFrames(matchup.algorithmB, sharedListState)
                Pair(framesA, framesB)
            }
            SandboxCategory.HIERARCHICAL_TREE -> {
                val initialTreeState = VisualStructureState.HierarchyTreeState(nodes = persistentListOf())
                val framesA = BstOperationsGenerator().generateFrames(initialTreeState)
                val framesB = AvlRotationsGenerator().generateFrames(initialTreeState)
                Pair(framesA, framesB)
            }
            SandboxCategory.SPATIAL_GRID_GRAPH -> {
                val sharedGridState = GraphLayoutEngine.layoutGrid(
                    rows = 5,
                    cols = 5,
                    obstacles = setOf(Pair(1, 1), Pair(1, 2), Pair(2, 2), Pair(3, 1))
                )
                val framesA = when (matchup.algorithmA) {
                    AlgorithmId.DIJKSTRA_ASTAR -> DijkstraAStarGenerator(useAStar = matchup.useAStarA).generateFrames(sharedGridState)
                    else -> GraphBfsDfsGenerator(useDfs = matchup.useDfsA).generateFrames(sharedGridState)
                }
                val framesB = when (matchup.algorithmB) {
                    AlgorithmId.DIJKSTRA_ASTAR -> DijkstraAStarGenerator(useAStar = matchup.useAStarB).generateFrames(sharedGridState)
                    else -> GraphBfsDfsGenerator(useDfs = matchup.useDfsB).generateFrames(sharedGridState)
                }
                Pair(framesA, framesB)
            }
        }
        return if (lens == ExperienceLens.EVERYDAY) {
            Pair(
                EverydayHumanLensMapper.transformTrace(matchup.algorithmA, rawPair.first),
                EverydayHumanLensMapper.transformTrace(matchup.algorithmB, rawPair.second)
            )
        } else {
            rawPair
        }
    }

    /**
     * Backward-compatible 5-arg overload generating synchronized frame sequences from an identical seeded dataset.
     */
    fun generateMatchupFrames(
        algorithmA: AlgorithmId,
        algorithmB: AlgorithmId,
        category: SandboxCategory,
        seed: Long = 42L,
        arraySize: Int = 10
    ): Pair<ImmutableList<AlgorithmFrame>, ImmutableList<AlgorithmFrame>> {
        val synthetic = RaceMatchup(
            id = "custom_${algorithmA.id}_vs_${algorithmB.id}",
            title = "${algorithmA.title} vs ${algorithmB.title}",
            category = category,
            algorithmA = algorithmA,
            algorithmB = algorithmB,
            description = ""
        )
        return generateMatchupFrames(
            matchup = synthetic,
            inputPreset = InputPreset.RANDOM,
            seed = seed,
            arraySize = arraySize
        )
    }

    private fun generateArrayFrames(
        algorithmId: AlgorithmId,
        initialState: VisualStructureState.ArrayState
    ): ImmutableList<AlgorithmFrame> {
        val generator: AlgorithmGenerator<VisualStructureState.ArrayState> = when (algorithmId) {
            AlgorithmId.BUBBLE_SORT -> BubbleSortGenerator()
            AlgorithmId.QUICK_SORT -> QuickSortGenerator()
            AlgorithmId.INSERTION_SORT -> InsertionSortGenerator()
            AlgorithmId.MERGE_SORT -> MergeSortGenerator()
            AlgorithmId.TWO_POINTERS -> TwoPointersGenerator()
            AlgorithmId.BINARY_SEARCH -> BinarySearchGenerator()
            AlgorithmId.SLIDING_WINDOW -> SlidingWindowGenerator()
            else -> BubbleSortGenerator()
        }
        return generator.generateFrames(initialState)
    }

    private fun generateLinkedFrames(
        algorithmId: AlgorithmId,
        initialState: VisualStructureState.LinkedNodeState
    ): ImmutableList<AlgorithmFrame> {
        return when (algorithmId) {
            AlgorithmId.LINKED_LIST_REVERSAL -> LinkedListReversalGenerator().generateFrames(initialState)
            AlgorithmId.FLOYD_CYCLE -> FloydCycleGenerator().generateFrames(initialState)
            AlgorithmId.STACK_QUEUE_LIFO_FIFO -> StackQueueGenerator().generateFrames(initialState)
            else -> LinkedListReversalGenerator().generateFrames(initialState)
        }
    }
}
