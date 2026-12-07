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
 * Cluster 1: Two Pointers Sequence Generator.
 * Narrowing pointers (left, right) finding target pair sum in sorted array.
 */
class TwoPointersGenerator(
    private val customTarget: Int? = null
) : AlgorithmGenerator<VisualStructureState.ArrayState> {

    override val algorithmId: AlgorithmId = AlgorithmId.TWO_POINTERS

    override fun generateFrames(initialState: VisualStructureState.ArrayState): ImmutableList<AlgorithmFrame> =
        generateFrames(initialState, "two_pointers_converge")

    override fun generateFrames(
        initialState: VisualStructureState.ArrayState,
        variantId: String
    ): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        if (initialState.items.size < 2) {
            accumulator.emitFrame(
                structureState = initialState,
                activeLineIndex = 1,
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "TWO POINTERS · TRIVIAL INPUT",
                    headline = "Need at least 2 elements to form a pair",
                    causalReason = "Two Pointers requires two distinct indices (left < right) to compute a pair sum."
                )
            )
            return accumulator.build()
        }

        // Ensure array is sorted for two pointers pair search
        val isSorted = initialState.items.zipWithNext().all { it.first.value <= it.second.value }
        val items: ImmutableList<ArrayNode> = if (isSorted) {
            initialState.items
        } else {
            initialState.items.sortedBy { it.value }.toImmutableList()
        }

        val target = when {
            customTarget != null -> customTarget
            variantId == "two_pointers_missing" -> findMissingPairTarget(items)
            initialState.targetValue != null -> initialState.targetValue
            else -> items[items.size / 4].value + items[3 * items.size / 4].value
        }

        var left = 0
        var right = items.size - 1

        // Line 1: Initialize pointers
        accumulator.emitFrame(
            structureState = initialState.copy(
                items = items,
                pointers = persistentMapOf("left" to left, "right" to right),
                activeIndices = persistentSetOf(left, right),
                activeSearchRange = left..right,
                targetValue = target
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("left", "$left (${items[left].value})", SemanticTone.FOCUS_VIOLET),
                VariableWatch("right", "$right (${items[right].value})", SemanticTone.FOCUS_VIOLET),
                VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
            ),
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "SETUP · TARGET = $target",
                headline = "Place left at idx 0 (${items[left].value}) and right at idx $right (${items[right].value})",
                causalReason = "Sorted order guarantees moving left rightwards raises the sum and moving right leftwards lowers it."
            )
        )

        var matchFound = false

        while (left < right && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES) {
            accumulator.incComparisons() // while (left < right)

            val leftVal = items[left].value
            val rightVal = items[right].value
            val currentSum = leftVal + rightVal
            val watches = listOf(
                VariableWatch("left", "$left ($leftVal)", SemanticTone.FOCUS_VIOLET),
                VariableWatch("right", "$right ($rightVal)", SemanticTone.FOCUS_VIOLET),
                VariableWatch("sum", currentSum.toString(), if (currentSum == target) SemanticTone.RESOLVED_MINT else SemanticTone.MUTATION_CORAL),
                VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
            )
            val currentArrayState = initialState.copy(
                items = items,
                pointers = persistentMapOf("left" to left, "right" to right),
                activeIndices = persistentSetOf(left, right),
                activeSearchRange = left..right,
                targetValue = target
            )

            // Line 2: Compute currentSum
            val cmpOp = when {
                currentSum == target -> "=="
                currentSum < target -> "<"
                else -> ">"
            }
            accumulator.emitFrame(
                structureState = currentArrayState,
                activeLineIndex = 2,
                variableWatches = watches,
                narrative = StepNarrative(
                    category = StepActionCategory.COMPARE,
                    phaseTitle = "COMPARE · TARGET = $target",
                    headline = "Sum $leftVal + $rightVal = $currentSum ($cmpOp $target)",
                    causalReason = "Testing the outermost candidate pair [idx $left, idx $right] against target $target.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout(
                            label = "$leftVal + $rightVal = $currentSum",
                            anchor = CalloutAnchor.PairIndices(left, right),
                            tone = if (currentSum == target) SemanticTone.RESOLVED_MINT else SemanticTone.FOCUS_VIOLET
                        )
                    )
                )
            )

            accumulator.incComparisons() // if (currentSum == target)
            if (currentSum == target) {
                matchFound = true
                accumulator.emitFrame(
                    structureState = currentArrayState.copy(
                        sortedIndices = persistentSetOf(left, right)
                    ),
                    activeLineIndex = 3,
                    variableWatches = watches + VariableWatch("status", "FOUND", SemanticTone.RESOLVED_MINT),
                    hapticCue = HapticCue.SUCCESS_LOCK,
                    expectedUserAction = ExpectedAction.KeepAndAdvance,
                    narrative = StepNarrative(
                        category = StepActionCategory.INVARIANT_LOCKED,
                        phaseTitle = "MATCH LOCKED · TARGET = $target",
                        headline = "Pair found: arr[$left] ($leftVal) + arr[$right] ($rightVal) = $target",
                        causalReason = "Exact sum reached; algorithm stops on the outermost valid pair ($left, $right).",
                        challengePrompt = "Sum $currentSum equals target $target. Confirm the match?",
                        challengeWrongHint = "$leftVal + $rightVal == $target, so lock this pair and stop.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("$leftVal + $rightVal == $target", CalloutAnchor.PairIndices(left, right), SemanticTone.RESOLVED_MINT)
                        )
                    )
                )
                break
            } else if (currentSum < target) {
                val nextLeft = left + 1
                accumulator.emitFrame(
                    structureState = currentArrayState,
                    activeLineIndex = 4,
                    variableWatches = watches,
                    expectedUserAction = ExpectedAction.MovePointer("left", nextLeft),
                    narrative = StepNarrative(
                        category = StepActionCategory.POINTER_ADVANCE,
                        phaseTitle = "SUM TOO SMALL · $currentSum < $target",
                        headline = "Sum $currentSum < $target -> Advance left to idx $nextLeft",
                        causalReason = "With sorted order, $leftVal paired with any index <= $right is <= $currentSum, so idx $left is eliminated.",
                        challengePrompt = "Sum $currentSum < $target. Which pointer must move inward?",
                        challengeWrongHint = "Moving right leftwards would shrink the sum further; advance left to idx $nextLeft to increase sum.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("$currentSum < $target · left++", CalloutAnchor.PairIndices(left, right), SemanticTone.MUTATION_CORAL)
                        )
                    )
                )
                left = nextLeft
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items,
                        pointers = persistentMapOf("left" to left, "right" to right),
                        activeIndices = persistentSetOf(left, right),
                        activeSearchRange = left..right,
                        targetValue = target
                    ),
                    activeLineIndex = 4,
                    variableWatches = listOf(
                        VariableWatch("left", "$left (${items[left].value})", SemanticTone.FOCUS_VIOLET),
                        VariableWatch("right", "$right ($rightVal)", SemanticTone.FOCUS_VIOLET),
                        VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.TICK,
                    narrative = StepNarrative(
                        category = StepActionCategory.POINTER_ADVANCE,
                        phaseTitle = "WINDOW NARROWED · [$left..$right]",
                        headline = "left moved to idx $left (${items[left].value})",
                        causalReason = "Active pair candidates now lie inside sorted subrange [$left..$right]."
                    )
                )
            } else {
                val nextRight = right - 1
                accumulator.emitFrame(
                    structureState = currentArrayState,
                    activeLineIndex = 5,
                    variableWatches = watches,
                    expectedUserAction = ExpectedAction.MovePointer("right", nextRight),
                    narrative = StepNarrative(
                        category = StepActionCategory.POINTER_ADVANCE,
                        phaseTitle = "SUM TOO LARGE · $currentSum > $target",
                        headline = "Sum $currentSum > $target -> Retreat right to idx $nextRight",
                        causalReason = "With sorted order, $rightVal paired with any index >= $left is >= $currentSum, so idx $right is eliminated.",
                        challengePrompt = "Sum $currentSum > $target. Which pointer must move inward?",
                        challengeWrongHint = "Moving left rightwards would raise the sum further; retreat right to idx $nextRight to decrease sum.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("$currentSum > $target · right--", CalloutAnchor.PairIndices(left, right), SemanticTone.MUTATION_CORAL)
                        )
                    )
                )
                right = nextRight
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items,
                        pointers = persistentMapOf("left" to left, "right" to right),
                        activeIndices = persistentSetOf(left, right),
                        activeSearchRange = left..right,
                        targetValue = target
                    ),
                    activeLineIndex = 5,
                    variableWatches = listOf(
                        VariableWatch("left", "$left ($leftVal)", SemanticTone.FOCUS_VIOLET),
                        VariableWatch("right", "$right (${items[right].value})", SemanticTone.FOCUS_VIOLET),
                        VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.TICK,
                    narrative = StepNarrative(
                        category = StepActionCategory.POINTER_ADVANCE,
                        phaseTitle = "WINDOW NARROWED · [$left..$right]",
                        headline = "right moved to idx $right (${items[right].value})",
                        causalReason = "Active pair candidates now lie inside sorted subrange [$left..$right]."
                    )
                )
            }
        }

        // Line 3 (found) or Line 6 (missing): Final termination frame
        accumulator.emitFrame(
            structureState = initialState.copy(
                items = items,
                pointers = persistentMapOf("left" to left, "right" to right),
                activeIndices = if (matchFound) persistentSetOf(left, right) else persistentSetOf(),
                sortedIndices = if (matchFound) persistentSetOf(left, right) else persistentSetOf(),
                activeSearchRange = if (matchFound) left..right else null,
                targetValue = target
            ),
            activeLineIndex = if (matchFound) 3 else 6,
            variables = mapOf(
                "result" to if (matchFound) "Pair($left, $right)" else "null",
                "comparisons" to accumulator.currentComparisons.toString()
            ),
            variableWatches = listOf(
                VariableWatch("result", if (matchFound) "Pair($left, $right)" else "null", if (matchFound) SemanticTone.RESOLVED_MINT else SemanticTone.MUTATION_CORAL),
                VariableWatch("target", target.toString(), SemanticTone.NEUTRAL),
                VariableWatch("comparisons", accumulator.currentComparisons.toString(), SemanticTone.NEUTRAL)
            ),
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = if (matchFound) "COMPLETE · PAIR FOUND" else "COMPLETE · TARGET MISSING",
                headline = if (matchFound) {
                    "Locked pair ($left, $right) summing to $target"
                } else {
                    "Pointers met at idx $left: no pair sums to $target"
                },
                causalReason = if (matchFound) {
                    "Both indices converged in linear O(n) time without nested loops."
                } else {
                    "Loop terminates when left == right because a single element cannot be paired with itself."
                }
            )
        )

        return accumulator.build()
    }

    private fun findMissingPairTarget(items: ImmutableList<ArrayNode>): Int {
        val pairSums = HashSet<Int>()
        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                pairSums.add(items[i].value + items[j].value)
            }
        }
        val midEstimate = items[items.size / 3].value + items[2 * items.size / 3].value
        for (offset in 1..40) {
            if ((midEstimate + offset) !in pairSums) return midEstimate + offset
            if ((midEstimate - offset) > 0 && (midEstimate - offset) !in pairSums) return midEstimate - offset
        }
        return items.last().value * 2 + 5
    }
}
