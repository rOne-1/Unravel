package com.unravel.core.engine.generator

import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmId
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
 * WP-63 Contract Verification Suite:
 * Locks down 100% code-sync bounds, narrative completeness, challenge diagnostics,
 * recursion depth validity, and zero UUID leaks across all 14 AlgorithmIds,
 * every declared AlgorithmVariantSpec, and every InputPreset.
 */
@OptIn(ExperimentalUuidApi::class)
class CodeSyncAndNarrativeContractTest {

    private val uuidRegex = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

    @Test
    @DisplayName("All 14 algorithms x all declared variants x all InputPresets satisfy CodeSync bounds, narrative, and zero-UUID contracts")
    fun testAllAlgorithmsVariantsAndPresetsContracts() {
        var totalRuns = 0
        var totalFramesVerified = 0

        for (algorithmId in AlgorithmId.entries) {
            val blueprint = AlgorithmBlueprintRegistry.getBlueprint(algorithmId)
            assertTrue(blueprint.variants.isNotEmpty(), "$algorithmId must declare at least 1 variant")

            for (variant in blueprint.variants) {
                val codeSpec = variant.codeSpec
                assertTrue(codeSpec.plainLogicLines.isNotEmpty(), "$algorithmId/${variant.variantId} has empty plainLogicLines")
                assertTrue(codeSpec.kotlinCodeLines.isNotEmpty(), "$algorithmId/${variant.variantId} has empty kotlinCodeLines")

                for (preset in InputPreset.entries) {
                    val frames = runGenerator(algorithmId, variant.variantId, preset)
                    assertTrue(frames.isNotEmpty(), "$algorithmId/${variant.variantId}/$preset emitted 0 frames")
                    totalRuns++

                    for (frame in frames) {
                        totalFramesVerified++
                        val ctx = "$algorithmId/${variant.variantId}/$preset step=${frame.stepIndex}"

                        // 1. Dual-language line bounds (1-based)
                        assertTrue(
                            frame.codeSync.plainLineIndex in 1..codeSpec.plainLogicLines.size,
                            "$ctx: plainLineIndex ${frame.codeSync.plainLineIndex} out of 1..${codeSpec.plainLogicLines.size}"
                        )
                        assertTrue(
                            frame.codeSync.kotlinLineIndex in 1..codeSpec.kotlinCodeLines.size,
                            "$ctx: kotlinLineIndex ${frame.codeSync.kotlinLineIndex} out of 1..${codeSpec.kotlinCodeLines.size}"
                        )

                        // 2. Non-blank causal narrative on 100% of frames
                        assertTrue(frame.narrative.headline.isNotBlank(), "$ctx: headline is blank")
                        assertTrue(frame.narrative.causalReason.isNotBlank(), "$ctx: causalReason is blank")

                        // 3. Challenge frames must carry prompt and wrong-answer diagnostic hint
                        if (frame.expectedUserAction != null) {
                            assertTrue(
                                !frame.narrative.challengePrompt.isNullOrBlank(),
                                "$ctx: expectedUserAction present but challengePrompt is blank"
                            )
                            assertTrue(
                                !frame.narrative.challengeWrongHint.isNullOrBlank(),
                                "$ctx: expectedUserAction present but challengeWrongHint is blank"
                            )
                        }

                        // 4. Zero raw UUID leaks in VariableWatch or legacy variableBindings
                        for (watch in frame.codeSync.variableWatches) {
                            assertFalse(
                                uuidRegex.containsMatchIn(watch.displayValue),
                                "$ctx: UUID leak in VariableWatch(${watch.name}=${watch.displayValue})"
                            )
                        }
                        for ((k, v) in frame.codeSync.variableBindings) {
                            assertFalse(
                                uuidRegex.containsMatchIn(v),
                                "$ctx: UUID leak in variableBindings($k=$v)"
                            )
                        }

                        // 5. 1-based maxRecursionDepth >= callStack.size
                        assertTrue(
                            frame.metrics.maxRecursionDepth >= frame.callStack.size,
                            "$ctx: maxRecursionDepth (${frame.metrics.maxRecursionDepth}) < callStack.size (${frame.callStack.size})"
                        )
                    }
                }
            }
        }

        assertTrue(totalRuns >= 14 * InputPreset.entries.size, "Expected >= 56 variant/preset runs, got $totalRuns")
        assertTrue(totalFramesVerified > 500, "Expected > 500 verified frames, got $totalFramesVerified")
    }

    private fun runGenerator(
        algorithmId: AlgorithmId,
        variantId: String,
        preset: InputPreset
    ): ImmutableList<AlgorithmFrame> {
        val arrayState = InputPresetGenerator.generateInitialState(preset, size = 8, seed = 42L)
        return when (algorithmId) {
            AlgorithmId.TWO_POINTERS -> TwoPointersGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.SLIDING_WINDOW -> SlidingWindowGenerator(windowSize = 3).generateFrames(arrayState, variantId)
            AlgorithmId.BINARY_SEARCH -> BinarySearchGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.BUBBLE_SORT -> BubbleSortGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.INSERTION_SORT -> InsertionSortGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.MERGE_SORT -> MergeSortGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.QUICK_SORT -> QuickSortGenerator().generateFrames(arrayState, variantId)
            AlgorithmId.LINKED_LIST_REVERSAL -> {
                val values = arrayState.items.take(5).map { it.value }
                val linked = InputPresetGenerator.generateLinkedListState(values)
                LinkedListReversalGenerator().generateFrames(linked, variantId)
            }
            AlgorithmId.FLOYD_CYCLE -> {
                val values = arrayState.items.take(6).map { it.value }
                val cycleIdx = if (preset == InputPreset.REVERSED) null else 2
                val linked = InputPresetGenerator.generateLinkedListState(values, cycleEntryIndex = cycleIdx)
                FloydCycleGenerator().generateFrames(linked, variantId)
            }
            AlgorithmId.STACK_QUEUE_LIFO_FIFO -> {
                val values = arrayState.items.take(4).map { it.value }
                val linked = InputPresetGenerator.generateLinkedListState(values)
                StackQueueGenerator().generateFrames(linked, variantId)
            }
            AlgorithmId.BST_OPERATIONS -> {
                val treeNodes = arrayState.items.take(7).map { TreeNode(id = Uuid.random(), value = it.value) }.toImmutableList()
                val treeState = VisualStructureState.HierarchyTreeState(nodes = treeNodes)
                BstOperationsGenerator().generateFrames(treeState, variantId)
            }
            AlgorithmId.AVL_ROTATIONS -> {
                val treeNodes = arrayState.items.take(6).map { TreeNode(id = Uuid.random(), value = it.value) }.toImmutableList()
                val treeState = VisualStructureState.HierarchyTreeState(nodes = treeNodes)
                AvlRotationsGenerator().generateFrames(treeState, variantId)
            }
            AlgorithmId.GRAPH_BFS_DFS -> {
                val obstacles = when (preset) {
                    InputPreset.RANDOM -> setOf(Pair(1, 2), Pair(2, 2))
                    InputPreset.NEARLY_SORTED -> emptySet()
                    InputPreset.REVERSED -> setOf(Pair(1, 0), Pair(1, 1), Pair(1, 2), Pair(1, 3))
                    InputPreset.DUPLICATES -> setOf(Pair(2, 1), Pair(2, 2))
                }
                val grid = GraphLayoutEngine.layoutGrid(rows = 4, cols = 4, obstacles = obstacles)
                GraphBfsDfsGenerator().generateFrames(grid, variantId)
            }
            AlgorithmId.DIJKSTRA_ASTAR -> {
                val obstacles = when (preset) {
                    InputPreset.RANDOM -> setOf(Pair(1, 1), Pair(2, 1))
                    InputPreset.NEARLY_SORTED -> emptySet()
                    InputPreset.REVERSED -> setOf(Pair(1, 0), Pair(1, 1), Pair(1, 2), Pair(1, 3))
                    InputPreset.DUPLICATES -> setOf(Pair(2, 2))
                }
                val grid = GraphLayoutEngine.layoutGrid(rows = 4, cols = 4, obstacles = obstacles)
                DijkstraAStarGenerator().generateFrames(grid, variantId)
            }
        }
    }
}
