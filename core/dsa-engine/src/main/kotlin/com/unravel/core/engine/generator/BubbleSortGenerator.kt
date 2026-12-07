package com.unravel.core.engine.generator

import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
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
import kotlinx.collections.immutable.toImmutableSet

/**
 * Cluster 2: Bubble Sort Sequence Generator.
 * Adjacent pairwise comparisons, parabolic arc markers on swap, stability tie-breaking,
 * and O(n) early-exit detection on zero-swap passes.
 */
class BubbleSortGenerator : AlgorithmGenerator<VisualStructureState.ArrayState> {

    override val algorithmId: AlgorithmId = AlgorithmId.BUBBLE_SORT

    override fun generateFrames(initialState: VisualStructureState.ArrayState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val items = initialState.items.toMutableList()
        val n = items.size

        if (n < 2) {
            accumulator.emitFrame(
                structureState = initialState.copy(sortedIndices = items.indices.toImmutableSet()),
                activeLineIndex = 7,
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "BUBBLE SORT · TRIVIAL",
                    headline = "Array of size $n is already sorted",
                    causalReason = "Fewer than 2 elements have zero adjacent pairs to compare."
                )
            )
            return accumulator.build()
        }

        val sortedIndices = mutableSetOf<Int>()

        // Line 1: Outer loop setup
        accumulator.emitFrame(
            structureState = initialState.copy(items = items.toImmutableList()),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("n", n.toString(), SemanticTone.NEUTRAL),
                VariableWatch("pass", "1 / ${n - 1}", SemanticTone.FOCUS_VIOLET),
                VariableWatch("swaps", "0", SemanticTone.NEUTRAL)
            ),
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "SETUP · $n ELEMENTS",
                headline = "Begin Bubble Sort across $n bars",
                causalReason = "Each left-to-right pass bubbles the largest unsorted value to the right end."
            )
        )

        for (i in 0 until n - 1) {
            var swappedInPass = false

            for (j in 0 until n - 1 - i) {
                accumulator.incComparisons()
                val leftVal = items[j].value
                val rightVal = items[j + 1].value
                val needsSwap = leftVal > rightVal

                // Line 3: Compare adjacent neighbors
                if (n <= 25 || accumulator.frameCount < 800) {
                    val calloutLabel = when {
                        leftVal > rightVal -> "$leftVal > $rightVal · SWAP"
                        leftVal == rightVal -> "$leftVal == $rightVal · STABLE"
                        else -> "$leftVal < $rightVal · OK"
                    }
                    val reason = when {
                        leftVal > rightVal -> "$leftVal > $rightVal violates ascending order, so swap indices $j and ${j + 1}."
                        leftVal == rightVal -> "$leftVal == $rightVal: strict '>' does NOT swap equal values, preserving stability."
                        else -> "$leftVal < $rightVal is already in ascending order; keep order and advance j."
                    }
                    val wrongHint = if (needsSwap) {
                        "$leftVal > $rightVal, so the taller bar on the left must swap right with $rightVal."
                    } else if (leftVal == rightVal) {
                        "$leftVal == $rightVal: Bubble Sort uses strict '>' so equal bars stay in original order."
                    } else {
                        "$leftVal < $rightVal is already ordered; choose Keep Order."
                    }

                    accumulator.emitFrame(
                        structureState = initialState.copy(
                            items = items.toImmutableList(),
                            pointers = persistentMapOf("j" to j, "j+1" to j + 1),
                            activeIndices = persistentSetOf(j, j + 1),
                            sortedIndices = sortedIndices.toImmutableSet()
                        ),
                        activeLineIndex = 3,
                        variableWatches = listOf(
                            VariableWatch("pass", "${i + 1}", SemanticTone.NEUTRAL),
                            VariableWatch("arr[$j]", leftVal.toString(), SemanticTone.FOCUS_VIOLET),
                            VariableWatch("arr[${j + 1}]", rightVal.toString(), SemanticTone.FOCUS_VIOLET),
                            VariableWatch("swaps", accumulator.currentSwaps.toString(), SemanticTone.NEUTRAL)
                        ),
                        hapticCue = HapticCue.TICK,
                        expectedUserAction = if (needsSwap) ExpectedAction.SwapIndices(j, j + 1) else ExpectedAction.KeepAndAdvance,
                        narrative = StepNarrative(
                            category = StepActionCategory.COMPARE,
                            phaseTitle = "PASS ${i + 1} · COMPARE [$j, ${j + 1}]",
                            headline = "Compare $leftVal (idx $j) and $rightVal (idx ${j + 1}) -> ${if (needsSwap) "Swap" else "Keep"}",
                            causalReason = reason,
                            challengePrompt = "Compare $leftVal and $rightVal at indices ($j, ${j + 1}). Swap or keep order?",
                            challengeWrongHint = wrongHint,
                            canvasCallouts = persistentListOf(
                                CanvasCallout(
                                    label = calloutLabel,
                                    anchor = CalloutAnchor.PairIndices(j, j + 1),
                                    tone = if (needsSwap) SemanticTone.MUTATION_CORAL else SemanticTone.FOCUS_VIOLET
                                )
                            )
                        )
                    )
                }

                if (needsSwap) {
                    val temp = items[j]
                    items[j] = items[j + 1]
                    items[j + 1] = temp
                    swappedInPass = true

                    accumulator.incSwaps()
                    accumulator.incMutations()

                    // Line 4: Swap elements
                    if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
                        accumulator.emitFrame(
                            structureState = initialState.copy(
                                items = items.toImmutableList(),
                                pointers = persistentMapOf("j" to j, "j+1" to j + 1),
                                activeIndices = persistentSetOf(j, j + 1),
                                mutatingIndices = persistentSetOf(j, j + 1),
                                sortedIndices = sortedIndices.toImmutableSet()
                            ),
                            activeLineIndex = 4,
                            variableWatches = listOf(
                                VariableWatch("swapped", "$leftVal <-> $rightVal", SemanticTone.MUTATION_CORAL),
                                VariableWatch("swaps", accumulator.currentSwaps.toString(), SemanticTone.MUTATION_CORAL)
                            ),
                            hapticCue = HapticCue.SWAP_THUD,
                            narrative = StepNarrative(
                                category = StepActionCategory.SWAP,
                                phaseTitle = "PASS ${i + 1} · SWAP",
                                headline = "Swapped $leftVal right and $rightVal left at [$j, ${j + 1}]",
                                causalReason = "Moving the larger bar $leftVal rightwards advances it toward the sorted tail.",
                                canvasCallouts = persistentListOf(
                                    CanvasCallout("SWAP $rightVal <-> $leftVal", CalloutAnchor.PairIndices(j, j + 1), SemanticTone.MUTATION_CORAL)
                                )
                            )
                        )
                    }
                }
            }

            // Lock suffix element (n - 1 - i) into sorted set
            val lockedIdx = n - 1 - i
            sortedIndices.add(lockedIdx)

            // Early exit optimization if array is fully sorted
            if (!swappedInPass) {
                for (k in 0 until lockedIdx) sortedIndices.add(k)
                if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
                    accumulator.emitFrame(
                        structureState = initialState.copy(
                            items = items.toImmutableList(),
                            sortedIndices = sortedIndices.toImmutableSet()
                        ),
                        activeLineIndex = 6,
                        variableWatches = listOf(
                            VariableWatch("pass", "${i + 1}", SemanticTone.RESOLVED_MINT),
                            VariableWatch("swapped", "false", SemanticTone.RESOLVED_MINT)
                        ),
                        hapticCue = HapticCue.SUCCESS_LOCK,
                        narrative = StepNarrative(
                            category = StepActionCategory.INVARIANT_LOCKED,
                            phaseTitle = "EARLY EXIT · 0 SWAPS IN PASS ${i + 1}",
                            headline = "Zero swaps across pass ${i + 1} -> Array already sorted!",
                            causalReason = "No adjacent inversions exist anywhere in [0..$lockedIdx], enabling O(n) early termination."
                        )
                    )
                }
                break
            } else if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items.toImmutableList(),
                        sortedIndices = sortedIndices.toImmutableSet()
                    ),
                    activeLineIndex = 5,
                    variableWatches = listOf(
                        VariableWatch("lockedIdx", "$lockedIdx (${items[lockedIdx].value})", SemanticTone.RESOLVED_MINT),
                        VariableWatch("swaps", accumulator.currentSwaps.toString(), SemanticTone.NEUTRAL)
                    ),
                    hapticCue = HapticCue.SUCCESS_LOCK,
                    narrative = StepNarrative(
                        category = StepActionCategory.INVARIANT_LOCKED,
                        phaseTitle = "PASS ${i + 1} COMPLETE",
                        headline = "Locked ${items[lockedIdx].value} at final sorted index $lockedIdx",
                        causalReason = "${items[lockedIdx].value} is the maximum of the unsorted prefix and will never move again.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("LOCKED", CalloutAnchor.SingleIndex(lockedIdx), SemanticTone.RESOLVED_MINT)
                        )
                    )
                )
            }
        }

        // Lock all elements at completion
        for (idx in 0 until n) sortedIndices.add(idx)

        // Line 7: Final sorted frame
        accumulator.emitFrame(
            structureState = initialState.copy(
                items = items.toImmutableList(),
                sortedIndices = sortedIndices.toImmutableSet()
            ),
            activeLineIndex = 7,
            variables = mapOf(
                "status" to "SORTED",
                "totalComparisons" to accumulator.currentComparisons.toString(),
                "totalSwaps" to accumulator.currentSwaps.toString()
            ),
            variableWatches = listOf(
                VariableWatch("status", "SORTED", SemanticTone.RESOLVED_MINT),
                VariableWatch("comparisons", accumulator.currentComparisons.toString(), SemanticTone.NEUTRAL),
                VariableWatch("swaps", accumulator.currentSwaps.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · SORTED",
                headline = "All $n elements sorted (${accumulator.currentComparisons} cmp, ${accumulator.currentSwaps} swaps)",
                causalReason = "Every adjacent pair satisfies arr[k] <= arr[k+1] with equal-element stability preserved."
            )
        )

        return accumulator.build()
    }
}
