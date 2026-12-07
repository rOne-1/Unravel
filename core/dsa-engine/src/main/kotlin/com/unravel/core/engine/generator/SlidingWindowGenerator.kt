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
import kotlinx.collections.immutable.toImmutableSet

/**
 * Cluster 1: Sliding Window Sequence Generator.
 * Tracks max sum subarray across a fixed sliding window of size K.
 */
class SlidingWindowGenerator(
    private val windowSize: Int? = null
) : AlgorithmGenerator<VisualStructureState.ArrayState> {

    override val algorithmId: AlgorithmId = AlgorithmId.SLIDING_WINDOW

    override fun generateFrames(initialState: VisualStructureState.ArrayState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val items = initialState.items
        if (items.isEmpty()) {
            accumulator.emitFrame(
                structureState = initialState,
                activeLineIndex = 1,
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "SLIDING WINDOW · EMPTY INPUT",
                    headline = "Array is empty; no window can be formed",
                    causalReason = "At least k elements are required to compute a k-wide window sum."
                )
            )
            return accumulator.build()
        }

        val n = items.size
        val k = windowSize ?: minOf(n, maxOf(2, n / 3))

        if (k > n) {
            accumulator.emitFrame(
                structureState = initialState,
                activeLineIndex = 1,
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "SLIDING WINDOW · k > n",
                    headline = "Window size k=$k exceeds array length n=$n",
                    causalReason = "A fixed window of size $k cannot fit inside $n elements."
                )
            )
            return accumulator.build()
        }

        var left = 0
        var right = k - 1
        var windowSum = (0 until k).sumOf { items[it].value }
        var maxSum = windowSum
        var bestRange = left..right

        // Line 3: Initial warm-up window [0..k-1]
        accumulator.emitFrame(
            structureState = initialState.copy(
                windowRange = left..right,
                pointers = persistentMapOf("left" to left, "right" to right),
                activeIndices = (left..right).toImmutableSet(),
                sortedIndices = bestRange.toImmutableSet()
            ),
            activeLineIndex = 3,
            variableWatches = listOf(
                VariableWatch("k", k.toString(), SemanticTone.NEUTRAL),
                VariableWatch("window", "[$left..$right]", SemanticTone.FOCUS_VIOLET),
                VariableWatch("windowSum", windowSum.toString(), SemanticTone.RESOLVED_MINT),
                VariableWatch("maxSum", maxSum.toString(), SemanticTone.RESOLVED_MINT)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "WARM-UP · WINDOW k = $k",
                headline = "Initial window [0..${k - 1}] sums to $windowSum (new max)",
                causalReason = "First k=$k bars establish the baseline windowSum without subtracting any element yet.",
                canvasCallouts = persistentListOf(
                    CanvasCallout("SUM = $windowSum", CalloutAnchor.PairIndices(left, right), SemanticTone.RESOLVED_MINT)
                )
            )
        )

        while (right < n - 1 && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES) {
            accumulator.incComparisons()

            val nextIncoming = items[right + 1].value
            val currentOutgoing = items[left].value

            // Line 2: Prepare to slide window right
            accumulator.emitFrame(
                structureState = initialState.copy(
                    windowRange = left..right,
                    pointers = persistentMapOf("left" to left, "right" to right),
                    activeIndices = (left..right).toImmutableSet(),
                    sortedIndices = bestRange.toImmutableSet()
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("window", "[$left..$right]", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("windowSum", windowSum.toString(), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("maxSum", maxSum.toString(), SemanticTone.RESOLVED_MINT)
                ),
                expectedUserAction = ExpectedAction.MovePointer("right", right + 1),
                narrative = StepNarrative(
                    category = StepActionCategory.WINDOW_SLIDE,
                    phaseTitle = "SLIDE · k = $k · BEST = $maxSum",
                    headline = "Slide frame right: add arr[${right + 1}] ($nextIncoming), drop arr[$left] ($currentOutgoing)",
                    causalReason = "Instead of re-summing all $k bars, O(1) update adds +$nextIncoming and subtracts -$currentOutgoing.",
                    challengePrompt = "Advance the right edge of the k=$k window to index ${right + 1}.",
                    challengeWrongHint = "The window slides 1 slot right from index $right to index ${right + 1}."
                )
            )

            // Line 6: Slide window right
            val prevSum = windowSum
            right++
            windowSum += nextIncoming - currentOutgoing
            left++

            accumulator.emitFrame(
                structureState = initialState.copy(
                    windowRange = left..right,
                    pointers = persistentMapOf("left" to left, "right" to right),
                    activeIndices = (left..right).toImmutableSet(),
                    sortedIndices = bestRange.toImmutableSet()
                ),
                activeLineIndex = 6,
                variableWatches = listOf(
                    VariableWatch("window", "[$left..$right]", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("delta", "+$nextIncoming -$currentOutgoing", SemanticTone.MUTATION_CORAL),
                    VariableWatch("windowSum", windowSum.toString(), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("maxSum", maxSum.toString(), SemanticTone.RESOLVED_MINT)
                ),
                hapticCue = HapticCue.TICK,
                narrative = StepNarrative(
                    category = StepActionCategory.WINDOW_SLIDE,
                    phaseTitle = "UPDATED · WINDOW [$left..$right]",
                    headline = "New sum: $prevSum + $nextIncoming - $currentOutgoing = $windowSum",
                    causalReason = "Window [$left..$right] maintains exact size k=$k in O(1) arithmetic.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("+$nextIncoming -$currentOutgoing = $windowSum", CalloutAnchor.PairIndices(left, right), SemanticTone.FOCUS_VIOLET)
                    )
                )
            )

            // Line 4-5: Compare windowSum > maxSum (strict > tie-breaker)
            accumulator.incComparisons()
            if (windowSum > maxSum) {
                val oldMax = maxSum
                maxSum = windowSum
                bestRange = left..right

                accumulator.emitFrame(
                    structureState = initialState.copy(
                        windowRange = left..right,
                        pointers = persistentMapOf("left" to left, "right" to right),
                        activeIndices = (left..right).toImmutableSet(),
                        sortedIndices = bestRange.toImmutableSet()
                    ),
                    activeLineIndex = 5,
                    variableWatches = listOf(
                        VariableWatch("window", "[$left..$right]", SemanticTone.RESOLVED_MINT),
                        VariableWatch("windowSum", windowSum.toString(), SemanticTone.RESOLVED_MINT),
                        VariableWatch("maxSum", maxSum.toString(), SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.SUCCESS_LOCK,
                    narrative = StepNarrative(
                        category = StepActionCategory.INVARIANT_LOCKED,
                        phaseTitle = "NEW MAXIMUM · BEST = $maxSum",
                        headline = "New max sum $maxSum at [$left..$right] (beats $oldMax)",
                        causalReason = "$windowSum > $oldMax strictly improves maxSum, locking [$left..$right] as the new best window.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("NEW MAX = $maxSum", CalloutAnchor.PairIndices(left, right), SemanticTone.RESOLVED_MINT)
                        )
                    )
                )
            } else if (windowSum == maxSum && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        windowRange = left..right,
                        pointers = persistentMapOf("left" to left, "right" to right),
                        activeIndices = (left..right).toImmutableSet(),
                        sortedIndices = bestRange.toImmutableSet()
                    ),
                    activeLineIndex = 4,
                    variableWatches = listOf(
                        VariableWatch("window", "[$left..$right]", SemanticTone.NEUTRAL),
                        VariableWatch("windowSum", windowSum.toString(), SemanticTone.NEUTRAL),
                        VariableWatch("maxSum", maxSum.toString(), SemanticTone.RESOLVED_MINT)
                    ),
                    narrative = StepNarrative(
                        category = StepActionCategory.COMPARE,
                        phaseTitle = "TIE-BREAKER · STRICT >",
                        headline = "Sum $windowSum ties maxSum $maxSum -> Keep [${bestRange.first}..${bestRange.last}]",
                        causalReason = "Strict '>' comparison preserves the earlier leftmost window [${bestRange.first}..${bestRange.last}] on ties."
                    )
                )
            }
        }

        // Line 7: Final result frame
        accumulator.emitFrame(
            structureState = initialState.copy(
                windowRange = bestRange,
                pointers = persistentMapOf("left" to bestRange.first, "right" to bestRange.last),
                activeIndices = bestRange.toImmutableSet(),
                sortedIndices = bestRange.toImmutableSet()
            ),
            activeLineIndex = 7,
            variables = mapOf(
                "maxSum" to maxSum.toString(),
                "bestWindow" to "${bestRange.first}..${bestRange.last}",
                "comparisons" to accumulator.currentComparisons.toString()
            ),
            variableWatches = listOf(
                VariableWatch("maxSum", maxSum.toString(), SemanticTone.RESOLVED_MINT),
                VariableWatch("bestWindow", "[${bestRange.first}..${bestRange.last}]", SemanticTone.RESOLVED_MINT),
                VariableWatch("comparisons", accumulator.currentComparisons.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · MAX SUM = $maxSum",
                headline = "Best k=$k window is [${bestRange.first}..${bestRange.last}] with sum $maxSum",
                causalReason = "Every bar entered and exited the window at most once, solving the problem in O(n) time.",
                canvasCallouts = persistentListOf(
                    CanvasCallout("BEST = $maxSum", CalloutAnchor.PairIndices(bestRange.first, bestRange.last), SemanticTone.RESOLVED_MINT)
                )
            )
        )

        return accumulator.build()
    }
}
