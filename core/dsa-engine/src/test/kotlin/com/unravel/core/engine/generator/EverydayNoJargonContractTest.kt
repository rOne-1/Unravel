package com.unravel.core.engine.generator

import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.EverydayHumanLensMapper
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * WP-91 Contract Verification Suite (JC-57 / JC-58 / A11Y-01):
 * Permanently enforces zero programmer jargon in ExperienceLens.EVERYDAY across all 14 algorithms,
 * all declared variants, all blueprints, human pointer roles, PREDICT checkpoint parity, and
 * the < 2.0 MB retained trace heap ceiling.
 */
@OptIn(ExperimentalUuidApi::class)
class EverydayNoJargonContractTest {

    private val bannedTokens = EverydayHumanLensMapper.BANNED_EVERYDAY_TOKENS

    private fun assertNoBannedTokens(text: String, context: String) {
        for (token in bannedTokens) {
            assertFalse(
                text.contains(token, ignoreCase = true),
                "$context contained banned JC-58 jargon token '$token' in: \"$text\""
            )
        }
    }

    @Test
    @DisplayName("WP-91: All 14 AlgorithmConceptBlueprints populate Everyday fields, >= 3 BridgeTerms, and 0 banned jargon tokens")
    fun testAllFourteenBlueprintsHaveZeroJargonEverydayMetadataAndBridgeTerms() {
        for (algoId in AlgorithmId.entries) {
            val bp = AlgorithmBlueprintRegistry.getBlueprint(algoId)
            val ctx = "Blueprint($algoId)"

            assertTrue(bp.everydaySubtitle.isNotBlank(), "$ctx: everydaySubtitle must not be blank")
            assertTrue(bp.everydayAnalogy.isNotBlank(), "$ctx: everydayAnalogy must not be blank")
            assertTrue(bp.goldenRulePlain.isNotBlank(), "$ctx: goldenRulePlain must not be blank")
            assertTrue(bp.tieRulePlain.isNotBlank(), "$ctx: tieRulePlain must not be blank")
            assertTrue(bp.speedIntuitionPlain.isNotBlank(), "$ctx: speedIntuitionPlain must not be blank")
            assertTrue(bp.bridgeTerms.size >= 3, "$ctx: must provide >= 3 BridgeTerm entries (found ${bp.bridgeTerms.size})")

            assertNoBannedTokens(bp.everydaySubtitle, "$ctx.everydaySubtitle")
            assertNoBannedTokens(bp.everydayAnalogy, "$ctx.everydayAnalogy")
            assertNoBannedTokens(bp.goldenRulePlain, "$ctx.goldenRulePlain")
            assertNoBannedTokens(bp.tieRulePlain, "$ctx.tieRulePlain")
            assertNoBannedTokens(bp.speedIntuitionPlain, "$ctx.speedIntuitionPlain")

            for (term in bp.bridgeTerms) {
                assertTrue(term.everydayTerm.isNotBlank(), "$ctx: BridgeTerm.everydayTerm blank")
                assertTrue(term.csTerm.isNotBlank(), "$ctx: BridgeTerm.csTerm blank")
                assertTrue(term.plainMeaning.isNotBlank(), "$ctx: BridgeTerm.plainMeaning blank")
                assertTrue(term.codeSnippetHint.isNotBlank(), "$ctx: BridgeTerm.codeSnippetHint blank")
            }
        }
    }

    @Test
    @DisplayName("WP-91: All 14 algorithms x all variants in EVERYDAY lens emit 0 banned jargon tokens, <= 24-char callouts, and human pointer roles")
    fun testAllFourteenAlgorithmsAndVariantsZeroJargonInEverydayLens() {
        var totalFrames = 0

        for (algoId in AlgorithmId.entries) {
            val bp = AlgorithmBlueprintRegistry.getBlueprint(algoId)
            for (variant in bp.variants) {
                val frames = runGenerator(algoId, variant.variantId, ExperienceLens.EVERYDAY)
                assertTrue(frames.isNotEmpty(), "$algoId/${variant.variantId} emitted 0 EVERYDAY frames")
                assertTrue(frames.size <= AlgorithmGenerator.MAX_FRAMES, "$algoId/${variant.variantId} exceeded MAX_FRAMES")

                for (frame in frames) {
                    totalFrames++
                    val ctx = "EVERYDAY[$algoId/${variant.variantId} step=${frame.stepIndex}]"
                    val n = frame.narrative

                    assertTrue(n.headline.isNotBlank(), "$ctx: headline blank")
                    assertTrue(n.causalReason.isNotBlank(), "$ctx: causalReason blank")
                    assertNoBannedTokens(n.phaseTitle, "$ctx.phaseTitle")
                    assertNoBannedTokens(n.headline, "$ctx.headline")
                    assertNoBannedTokens(n.causalReason, "$ctx.causalReason")
                    n.challengePrompt?.let { assertNoBannedTokens(it, "$ctx.challengePrompt") }
                    n.challengeWrongHint?.let { assertNoBannedTokens(it, "$ctx.challengeWrongHint") }

                    for (callout in n.canvasCallouts) {
                        assertNoBannedTokens(callout.label, "$ctx.callout")
                        assertTrue(
                            callout.label.length <= 24,
                            "$ctx: callout '${callout.label}' exceeds 24 chars (${callout.label.length})"
                        )
                    }

                    when (val st = frame.structureState) {
                        is VisualStructureState.ArrayState -> {
                            for (key in st.pointers.keys) {
                                assertNoBannedTokens(key, "$ctx.arrayPointer")
                            }
                        }
                        is VisualStructureState.LinkedNodeState -> {
                            for (key in st.pointers.keys) {
                                assertNoBannedTokens(key, "$ctx.linkedPointer")
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        assertTrue(totalFrames > 100, "Must verify full multi-algorithm EVERYDAY trace corpus")

        // Verify canonical human pointer role mappings
        val bsFrames = runGenerator(AlgorithmId.BINARY_SEARCH, "bs_present", ExperienceLens.EVERYDAY)
        val bsPointers = bsFrames.flatMap { (it.structureState as VisualStructureState.ArrayState).pointers.keys }.toSet()
        assertTrue("Start" in bsPointers && "End" in bsPointers, "Binary Search EVERYDAY must use Start/End pointers (found $bsPointers)")

        val qsFrames = runGenerator(AlgorithmId.QUICK_SORT, "quicksort_lomuto", ExperienceLens.EVERYDAY)
        val qsPointers = qsFrames.flatMap { (it.structureState as VisualStructureState.ArrayState).pointers.keys }.toSet()
        assertTrue("Divider" in qsPointers, "QuickSort EVERYDAY must map pivot -> Divider (found $qsPointers)")

        val floydFrames = runGenerator(AlgorithmId.FLOYD_CYCLE, "floyd_cycle_present", ExperienceLens.EVERYDAY)
        val floydPointers = floydFrames.flatMap { (it.structureState as VisualStructureState.LinkedNodeState).pointers.keys }.toSet()
        assertTrue("1-Step" in floydPointers && "2-Step" in floydPointers, "Floyd EVERYDAY must use 1-Step/2-Step (found $floydPointers)")
    }

    @Test
    @DisplayName("WP-91: PREDICT checkpoint integrity and < 2.0 MB retained heap hold in EVERYDAY lens")
    fun testPredictIntegrityAndSub2MbHeapInEverydayLens() {
        // 1. Pre-pop frontier integrity in EVERYDAY lens
        for (algoId in listOf(AlgorithmId.GRAPH_BFS_DFS, AlgorithmId.DIJKSTRA_ASTAR)) {
            val bp = AlgorithmBlueprintRegistry.getBlueprint(algoId)
            for (variant in bp.variants) {
                val frames = runGenerator(algoId, variant.variantId, ExperienceLens.EVERYDAY)
                for (frame in frames) {
                    val act = frame.expectedUserAction as? ExpectedAction.ExpandFrontierNode ?: continue
                    val grid = frame.structureState as VisualStructureState.SpatialGridGraphState
                    assertTrue(act.vertexId in grid.frontierIds, "EVERYDAY $algoId pre-pop frontier check failed")
                    assertFalse(act.vertexId in grid.visitedIds, "EVERYDAY $algoId must not pre-visit expected vertex")
                    assertFalse(act.vertexId in grid.shortestPathIds, "EVERYDAY $algoId must not pre-highlight expected vertex")
                }
            }
        }

        // 2. Sub-2MB retained heap & single-lens allocation check on worst-case V=30 dense Dijkstra in EVERYDAY lens
        val denseGrid = GraphLayoutEngine.layoutGrid(
            rows = 5,
            cols = 6,
            obstacles = setOf(1 to 2, 2 to 2, 3 to 2, 2 to 4),
            startCoord = 0 to 0,
            targetCoord = 4 to 5
        )
        val generator = DijkstraAStarGenerator()
        // Warm up generator & mapper classes so one-time classloading is excluded from retained trace heap.
        val techFrames = generator.generateFrames(denseGrid, "dijkstra_uniform", ExperienceLens.TECHNICAL_CODE)
        val warmupEveryday = generator.generateFrames(denseGrid, "dijkstra_uniform", ExperienceLens.EVERYDAY)
        assertEquals(techFrames.size, warmupEveryday.size, "EVERYDAY and TECHNICAL_CODE traces must have identical frame counts")

        // Verify single-lens string footprint remains compact (< 256 KB string bytes; no dual-lens duplication)
        val everydayStringBytes: Long = warmupEveryday.sumOf { frame ->
            val n = frame.narrative
            val chars = n.phaseTitle.length +
                n.headline.length +
                n.causalReason.length +
                (n.challengePrompt?.length ?: 0) +
                (n.challengeWrongHint?.length ?: 0) +
                n.canvasCallouts.sumOf { it.label.length }
            chars.toLong() * 2L
        }
        assertTrue(
            everydayStringBytes < 256L * 1024L,
            "EVERYDAY single-lens string payload ($everydayStringBytes B) must remain compact (< 256 KB)"
        )

        val runtime = Runtime.getRuntime()
        repeat(2) {
            System.gc()
            Thread.sleep(25)
        }
        val beforeBytes = runtime.totalMemory() - runtime.freeMemory()

        val heavyFrames = generator.generateFrames(denseGrid, "dijkstra_uniform", ExperienceLens.EVERYDAY)

        repeat(2) {
            System.gc()
            Thread.sleep(25)
        }
        val afterBytes = runtime.totalMemory() - runtime.freeMemory()
        val deltaBytes = (afterBytes - beforeBytes).coerceAtLeast(0L)
        assertTrue(heavyFrames.isNotEmpty() && heavyFrames.size <= AlgorithmGenerator.MAX_FRAMES)
        assertTrue(
            deltaBytes < 2L * 1024L * 1024L,
            "Retained EVERYDAY trace heap (${deltaBytes / 1024} KB) must remain < 2048 KB (NFR-02)"
        )
    }

    @Test
    @DisplayName("WP-102: EVERYDAY lens enforces zero pointer-index leaks, zero math-shorthand in prose, zero QuickSort pivot leaks, and uppercase sentence starts")
    fun testEverydaySentenceHygieneAndZeroMathShorthand() {
        val leakedSpotRegex = Regex("""\bspot\s+(high|low|mid|i|j|left|right)\b""", RegexOption.IGNORE_CASE)
        val rawOperators = listOf("..", ">=", "<=", "!=", "==")

        for (algoId in AlgorithmId.entries) {
            val bp = AlgorithmBlueprintRegistry.getBlueprint(algoId)
            for (variant in bp.variants) {
                val frames = runGenerator(algoId, variant.variantId, ExperienceLens.EVERYDAY)
                for (frame in frames) {
                    val ctx = "WP102[$algoId/${variant.variantId} step=${frame.stepIndex}]"
                    val n = frame.narrative
                    val proseFields = listOfNotNull(
                        "headline" to n.headline,
                        "causalReason" to n.causalReason,
                        n.challengePrompt?.let { "challengePrompt" to it },
                        n.challengeWrongHint?.let { "challengeWrongHint" to it }
                    )

                    for ((fieldName, text) in proseFields) {
                        val trimmed = text.trim()
                        if (trimmed.isNotEmpty() && trimmed[0].isLetter()) {
                            assertTrue(
                                trimmed[0].isUpperCase(),
                                "$ctx.$fieldName must start with an uppercase letter: \"$trimmed\""
                            )
                        }
                        assertFalse(
                            leakedSpotRegex.containsMatchIn(trimmed),
                            "$ctx.$fieldName leaked unmapped pointer index in: \"$trimmed\""
                        )
                        for (op in rawOperators) {
                            assertFalse(
                                trimmed.contains(op),
                                "$ctx.$fieldName leaked raw math/slice operator '$op' in: \"$trimmed\""
                            )
                        }
                        if (algoId == AlgorithmId.QUICK_SORT) {
                            assertFalse(
                                trimmed.contains("pivot", ignoreCase = true),
                                "$ctx.$fieldName leaked 'pivot' in QuickSort EVERYDAY prose: \"$trimmed\""
                            )
                        }
                    }

                    if (algoId == AlgorithmId.QUICK_SORT) {
                        for (callout in n.canvasCallouts) {
                            assertFalse(
                                callout.label.contains("pivot", ignoreCase = true),
                                "$ctx.callout leaked 'pivot' in QuickSort EVERYDAY callout: \"${callout.label}\""
                            )
                        }
                        val ptrs = (frame.structureState as? VisualStructureState.ArrayState)?.pointers?.keys.orEmpty()
                        assertFalse(
                            ptrs.any { it.contains("pivot", ignoreCase = true) },
                            "$ctx.pointers leaked 'pivot' in QuickSort EVERYDAY pointers: $ptrs"
                        )
                    }
                }
            }
        }

        // Explicitly verify QuickSort Step 0 callout uses DIVIDER = (never PIVOT =)
        val qsFirst = runGenerator(AlgorithmId.QUICK_SORT, "quicksort_lomuto", ExperienceLens.EVERYDAY).first()
        assertTrue(
            qsFirst.narrative.canvasCallouts.any { it.label.startsWith("DIVIDER =") },
            "QuickSort EVERYDAY Step 0 must emit 'DIVIDER = ...' callout (found ${qsFirst.narrative.canvasCallouts.map { it.label }})"
        )
    }

    private fun runGenerator(
        algorithmId: AlgorithmId,
        variantId: String,
        lens: ExperienceLens
    ): ImmutableList<AlgorithmFrame> {
        val arrayState = InputPresetGenerator.generateInitialState(
            preset = InputPreset.RANDOM,
            size = 8,
            seed = 42L
        )
        return when (algorithmId) {
            AlgorithmId.TWO_POINTERS -> TwoPointersGenerator().generateFrames(arrayState, variantId, lens)
            AlgorithmId.SLIDING_WINDOW -> SlidingWindowGenerator().generateFrames(arrayState, variantId, lens)
            AlgorithmId.BINARY_SEARCH -> BinarySearchGenerator().generateFrames(arrayState, variantId, lens)
            AlgorithmId.BUBBLE_SORT -> BubbleSortGenerator().generateFrames(arrayState, variantId, lens)
            AlgorithmId.INSERTION_SORT -> InsertionSortGenerator().generateFrames(arrayState, variantId, lens)
            AlgorithmId.MERGE_SORT -> MergeSortGenerator().generateFrames(arrayState, variantId, lens)
            AlgorithmId.QUICK_SORT -> QuickSortGenerator().generateFrames(arrayState, variantId, lens)
            AlgorithmId.LINKED_LIST_REVERSAL -> {
                val linked = InputPresetGenerator.generateLinkedListState(listOf(10, 20, 30, 40, 50))
                LinkedListReversalGenerator().generateFrames(linked, variantId, lens)
            }
            AlgorithmId.FLOYD_CYCLE -> {
                val linked = InputPresetGenerator.generateLinkedListState(listOf(10, 20, 30, 40, 50), cycleEntryIndex = 2)
                FloydCycleGenerator().generateFrames(linked, variantId, lens)
            }
            AlgorithmId.STACK_QUEUE_LIFO_FIFO -> {
                val linked = InputPresetGenerator.generateLinkedListState(listOf(10, 20, 30))
                StackQueueGenerator().generateFrames(linked, variantId, lens)
            }
            AlgorithmId.BST_OPERATIONS -> {
                val tree = VisualStructureState.HierarchyTreeState(
                    nodes = listOf(50, 30, 70, 20, 40, 60, 80).map { TreeNode(id = Uuid.random(), value = it) }.toImmutableList()
                )
                BstOperationsGenerator().generateFrames(tree, variantId, lens)
            }
            AlgorithmId.AVL_ROTATIONS -> {
                val tree = VisualStructureState.HierarchyTreeState(
                    nodes = listOf(30, 20, 10).map { TreeNode(id = Uuid.random(), value = it) }.toImmutableList()
                )
                AvlRotationsGenerator().generateFrames(tree, variantId, lens)
            }
            AlgorithmId.GRAPH_BFS_DFS -> {
                val grid = GraphLayoutEngine.layoutGrid(rows = 4, cols = 4, obstacles = setOf(1 to 1, 2 to 2))
                GraphBfsDfsGenerator().generateFrames(grid, variantId, lens)
            }
            AlgorithmId.DIJKSTRA_ASTAR -> {
                val grid = GraphLayoutEngine.layoutGrid(rows = 4, cols = 4, obstacles = setOf(1 to 1, 2 to 2))
                DijkstraAStarGenerator().generateFrames(grid, variantId, lens)
            }
        }
    }
}
