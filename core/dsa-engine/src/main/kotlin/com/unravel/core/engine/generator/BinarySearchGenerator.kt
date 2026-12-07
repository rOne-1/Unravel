package com.unravel.core.engine.generator

import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ArrayNode
import com.unravel.core.engine.model.CalloutAnchor
import com.unravel.core.engine.model.CanvasCallout
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.HapticCue
import com.unravel.core.engine.model.SemanticTone
import com.unravel.core.engine.model.StepActionCategory
import com.unravel.core.engine.model.StepNarrative
import com.unravel.core.engine.model.VariableWatch
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList

/**
 * Cluster 1: Binary Search Sequence Generator.
 * Divide-and-conquer search on sorted array with cumulative activeSearchRange [low..high]
 * (remediating DEFECT-BETA-010), visible targetValue, and floor midpoint tie-breaker narratives.
 */
class BinarySearchGenerator(
    private val customTarget: Int? = null
) : AlgorithmGenerator<VisualStructureState.ArrayState> {

    override val algorithmId: AlgorithmId = AlgorithmId.BINARY_SEARCH

    override fun generateFrames(initialState: VisualStructureState.ArrayState): ImmutableList<AlgorithmFrame> =
        generateFrames(initialState, "binary_search_present")

    override fun generateFrames(
        initialState: VisualStructureState.ArrayState,
        variantId: String
    ): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        if (initialState.items.isEmpty()) {
            accumulator.emitFrame(
                structureState = initialState,
                activeLineIndex = 1,
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "BINARY SEARCH · EMPTY INPUT",
                    headline = "Array is empty; cannot search",
                    causalReason = "Binary Search requires at least 1 sorted element."
                )
            )
            return accumulator.build()
        }

        val isSorted = initialState.items.zipWithNext().all { it.first.value <= it.second.value }
        val items: ImmutableList<ArrayNode> = if (isSorted) {
            initialState.items
        } else {
            initialState.items.sortedBy { it.value }.toImmutableList()
        }

        val n = items.size
        val target = when {
            customTarget != null -> customTarget
            variantId == "binary_search_missing" -> findMissingTarget(items)
            initialState.targetValue != null -> initialState.targetValue
            else -> items[minOf(n - 1, n * 3 / 4)].value
        }

        var low = 0
        var high = n - 1
        var lastDiscarded: IntRange? = null
        var foundIndex = -1

        val targetCallout = CanvasCallout(
            label = "TARGET = $target",
            anchor = CalloutAnchor.HorizontalThreshold(target),
            tone = SemanticTone.RESOLVED_MINT
        )

        // Line 1: Initialize active search range [low..high]
        accumulator.emitFrame(
            structureState = initialState.copy(
                items = items,
                pointers = persistentMapOf("low" to low, "high" to high),
                activeIndices = persistentSetOf(low, high),
                activeSearchRange = low..high,
                targetValue = target
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("low", low.toString(), SemanticTone.FOCUS_VIOLET),
                VariableWatch("high", high.toString(), SemanticTone.FOCUS_VIOLET),
                VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
            ),
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "SETUP · TARGET = $target",
                headline = "Search sorted range [$low..$high] for target $target",
                causalReason = "If $target exists in the sorted array, it is guaranteed to lie within active range [$low..$high].",
                canvasCallouts = persistentListOf(targetCallout)
            )
        )

        while (low <= high && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES) {
            accumulator.incComparisons()

            val rangeLen = high - low + 1
            val mid = low + (high - low) / 2
            val midVal = items[mid].value
            val evenBiasNote = if (rangeLen % 2 == 0) {
                "Even span [$low..$high] ($rangeLen bars): floor mid = $low + (${high - low})/2 = $mid picks the lower center."
            } else {
                "Odd span [$low..$high] ($rangeLen bars): exact center index is mid = $mid."
            }

            val stepWatches = listOf(
                VariableWatch("low", low.toString(), SemanticTone.FOCUS_VIOLET),
                VariableWatch("mid", "$mid ($midVal)", SemanticTone.FOCUS_VIOLET),
                VariableWatch("high", high.toString(), SemanticTone.FOCUS_VIOLET),
                VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
            )

            // Line 2: Compute floor midpoint mid
            accumulator.emitFrame(
                structureState = initialState.copy(
                    items = items,
                    pointers = persistentMapOf("low" to low, "mid" to mid, "high" to high),
                    activeIndices = persistentSetOf(mid),
                    discardedRange = lastDiscarded,
                    activeSearchRange = low..high,
                    targetValue = target
                ),
                activeLineIndex = 2,
                variableWatches = stepWatches,
                narrative = StepNarrative(
                    category = StepActionCategory.COMPARE,
                    phaseTitle = "PROBE MID · RANGE [$low..$high]",
                    headline = "Probe mid = idx $mid (value $midVal) against target $target",
                    causalReason = evenBiasNote,
                    canvasCallouts = persistentListOf(
                        targetCallout,
                        CanvasCallout("mid=$mid ($midVal)", CalloutAnchor.SingleIndex(mid), SemanticTone.FOCUS_VIOLET)
                    )
                )
            )

            accumulator.incComparisons()
            if (midVal == target) {
                foundIndex = mid
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items,
                        pointers = persistentMapOf("mid" to mid),
                        activeIndices = persistentSetOf(mid),
                        sortedIndices = persistentSetOf(mid),
                        discardedRange = lastDiscarded,
                        activeSearchRange = mid..mid,
                        targetValue = target
                    ),
                    activeLineIndex = 3,
                    variableWatches = stepWatches + VariableWatch("status", "FOUND", SemanticTone.RESOLVED_MINT),
                    hapticCue = HapticCue.SUCCESS_LOCK,
                    expectedUserAction = ExpectedAction.KeepAndAdvance,
                    narrative = StepNarrative(
                        category = StepActionCategory.INVARIANT_LOCKED,
                        phaseTitle = "FOUND · INDEX $mid",
                        headline = "Match! arr[$mid] ($midVal) == target $target",
                        causalReason = "Target located in ${accumulator.currentComparisons} comparisons via O(log n) halving.",
                        challengePrompt = "arr[$mid] is $midVal, matching target $target. Lock the result?",
                        challengeWrongHint = "$midVal == $target, so search succeeds at index $mid.",
                        canvasCallouts = persistentListOf(
                            targetCallout,
                            CanvasCallout("FOUND @ idx $mid", CalloutAnchor.SingleIndex(mid), SemanticTone.RESOLVED_MINT)
                        )
                    )
                )
                break
            } else if (midVal < target) {
                val nextLow = mid + 1
                lastDiscarded = 0..mid
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items,
                        pointers = persistentMapOf("low" to low, "mid" to mid, "high" to high),
                        activeIndices = persistentSetOf(mid),
                        discardedRange = lastDiscarded,
                        activeSearchRange = low..high,
                        targetValue = target
                    ),
                    activeLineIndex = 4,
                    variableWatches = stepWatches,
                    expectedUserAction = ExpectedAction.MovePointer("low", nextLow),
                    narrative = StepNarrative(
                        category = StepActionCategory.BRANCH,
                        phaseTitle = "HALVE RIGHT · $midVal < $target",
                        headline = "$midVal < $target -> Discard [$low..$mid], set low = $nextLow",
                        causalReason = "Because the array is sorted, everything <= arr[$mid] ($midVal) is too small; excluding mid guarantees progress.",
                        challengePrompt = "arr[$mid] ($midVal) < target ($target). Where should low move?",
                        challengeWrongHint = "Target $target is larger than $midVal, so eliminate [0..$mid] and set low = mid + 1 ($nextLow).",
                        canvasCallouts = persistentListOf(
                            targetCallout,
                            CanvasCallout("$midVal < $target · low=$nextLow", CalloutAnchor.SingleIndex(mid), SemanticTone.MUTATION_CORAL)
                        )
                    )
                )

                low = nextLow
                val nextActiveRange = if (low <= high) low..high else null
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items,
                        pointers = if (low <= high) persistentMapOf("low" to low, "high" to high) else persistentMapOf("low" to minOf(low, n - 1)),
                        activeIndices = if (low <= high) persistentSetOf(low, high) else persistentSetOf(),
                        discardedRange = lastDiscarded,
                        activeSearchRange = nextActiveRange,
                        targetValue = target
                    ),
                    activeLineIndex = 4,
                    variableWatches = listOf(
                        VariableWatch("low", low.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("high", high.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.TICK,
                    narrative = StepNarrative(
                        category = StepActionCategory.POINTER_ADVANCE,
                        phaseTitle = if (low <= high) "ACTIVE RANGE [$low..$high]" else "RANGE EXHAUSTED",
                        headline = if (low <= high) "Search space narrowed to [$low..$high]" else "low ($low) crossed high ($high)",
                        causalReason = "All bars outside [$low..$high] remain cumulatively eliminated.",
                        canvasCallouts = persistentListOf(targetCallout)
                    )
                )
            } else {
                val nextHigh = mid - 1
                lastDiscarded = mid until n
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items,
                        pointers = persistentMapOf("low" to low, "mid" to mid, "high" to high),
                        activeIndices = persistentSetOf(mid),
                        discardedRange = lastDiscarded,
                        activeSearchRange = low..high,
                        targetValue = target
                    ),
                    activeLineIndex = 5,
                    variableWatches = stepWatches,
                    expectedUserAction = ExpectedAction.MovePointer("high", nextHigh),
                    narrative = StepNarrative(
                        category = StepActionCategory.BRANCH,
                        phaseTitle = "HALVE LEFT · $midVal > $target",
                        headline = "$midVal > $target -> Discard [$mid..$high], set high = $nextHigh",
                        causalReason = "Because the array is sorted, everything >= arr[$mid] ($midVal) is too large; excluding mid guarantees progress.",
                        challengePrompt = "arr[$mid] ($midVal) > target ($target). Where should high move?",
                        challengeWrongHint = "Target $target is smaller than $midVal, so eliminate [$mid..${n - 1}] and set high = mid - 1 ($nextHigh).",
                        canvasCallouts = persistentListOf(
                            targetCallout,
                            CanvasCallout("$midVal > $target · high=$nextHigh", CalloutAnchor.SingleIndex(mid), SemanticTone.MUTATION_CORAL)
                        )
                    )
                )

                high = nextHigh
                val nextActiveRange = if (low <= high) low..high else null
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items,
                        pointers = if (low <= high) persistentMapOf("low" to low, "high" to high) else persistentMapOf("high" to maxOf(high, 0)),
                        activeIndices = if (low <= high) persistentSetOf(low, high) else persistentSetOf(),
                        discardedRange = lastDiscarded,
                        activeSearchRange = nextActiveRange,
                        targetValue = target
                    ),
                    activeLineIndex = 5,
                    variableWatches = listOf(
                        VariableWatch("low", low.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("high", high.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.TICK,
                    narrative = StepNarrative(
                        category = StepActionCategory.POINTER_ADVANCE,
                        phaseTitle = if (low <= high) "ACTIVE RANGE [$low..$high]" else "RANGE EXHAUSTED",
                        headline = if (low <= high) "Search space narrowed to [$low..$high]" else "high ($high) crossed low ($low)",
                        causalReason = "All bars outside [$low..$high] remain cumulatively eliminated.",
                        canvasCallouts = persistentListOf(targetCallout)
                    )
                )
            }
        }

        // Line 3 (found) or Line 6 (missing): Final frame
        accumulator.emitFrame(
            structureState = initialState.copy(
                items = items,
                pointers = if (foundIndex != -1) persistentMapOf("mid" to foundIndex) else persistentMapOf(),
                activeIndices = if (foundIndex != -1) persistentSetOf(foundIndex) else persistentSetOf(),
                sortedIndices = if (foundIndex != -1) persistentSetOf(foundIndex) else persistentSetOf(),
                discardedRange = if (foundIndex != -1) lastDiscarded else 0 until n,
                activeSearchRange = if (foundIndex != -1) foundIndex..foundIndex else null,
                targetValue = target
            ),
            activeLineIndex = if (foundIndex != -1) 3 else 6,
            variables = mapOf(
                "result" to foundIndex.toString(),
                "comparisons" to accumulator.currentComparisons.toString()
            ),
            variableWatches = listOf(
                VariableWatch("result", if (foundIndex != -1) "idx $foundIndex" else "-1 (missing)", if (foundIndex != -1) SemanticTone.RESOLVED_MINT else SemanticTone.MUTATION_CORAL),
                VariableWatch("target", target.toString(), SemanticTone.NEUTRAL),
                VariableWatch("comparisons", accumulator.currentComparisons.toString(), SemanticTone.NEUTRAL)
            ),
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = if (foundIndex != -1) "COMPLETE · FOUND @ $foundIndex" else "COMPLETE · TARGET MISSING",
                headline = if (foundIndex != -1) {
                    "Target $target confirmed at sorted index $foundIndex"
                } else {
                    "Target $target not present (low=$low > high=$high)"
                },
                causalReason = if (foundIndex != -1) {
                    "Halving eliminated half the remaining candidates on every probe."
                } else {
                    "When low exceeds high, every index has been proven != $target in O(log n) steps."
                },
                canvasCallouts = persistentListOf(targetCallout)
            )
        )

        return accumulator.build()
    }

    private fun findMissingTarget(items: ImmutableList<ArrayNode>): Int {
        val values = items.map { it.value }.toSet()
        // Pick an interior gap so binary search demonstrates cumulative elimination on BOTH sides
        val lowBound = items.first().value
        val highBound = items.last().value
        val preferred = items[items.size / 2].value + 1
        if (preferred in (lowBound + 1) until highBound && preferred !in values) return preferred
        for (v in (lowBound + 1) until highBound) {
            if (v !in values) return v
        }
        return highBound + 5
    }
}
