package com.unravel.core.engine.generator

import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ArrayNode
import com.unravel.core.engine.model.CallStackFrame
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
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet

/**
 * Cluster 2: Merge Sort Sequence Generator.
 * Divide-and-conquer recursion, 1-based maxRecursionDepth (DEFECT-BETA-009 fix),
 * auxiliary staging buffer, and <= stability tie-breaker narratives.
 */
class MergeSortGenerator : AlgorithmGenerator<VisualStructureState.ArrayState> {

    override val algorithmId: AlgorithmId = AlgorithmId.MERGE_SORT

    override fun generateFrames(initialState: VisualStructureState.ArrayState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val items = initialState.items.toMutableList()
        val n = items.size

        if (n < 2) {
            accumulator.emitFrame(
                structureState = initialState.copy(sortedIndices = items.indices.toImmutableSet()),
                activeLineIndex = 1,
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "MERGE SORT · TRIVIAL",
                    headline = "Array of size $n is already sorted",
                    causalReason = "Base case low >= high requires zero splits or merges."
                )
            )
            return accumulator.build()
        }

        val callStack = mutableListOf<CallStackFrame>()
        val sortedIndices = mutableSetOf<Int>()

        sortRange(initialState, items, 0, n - 1, 1, callStack, sortedIndices, accumulator)

        for (idx in 0 until n) sortedIndices.add(idx)

        // Line 7: Final completion frame
        accumulator.emitFrame(
            structureState = initialState.copy(
                items = items.toImmutableList(),
                sortedIndices = sortedIndices.toImmutableSet(),
                activeSearchRange = 0 until n
            ),
            activeLineIndex = 7,
            variables = mapOf(
                "status" to "SORTED",
                "totalComparisons" to accumulator.currentComparisons.toString(),
                "totalMutations" to accumulator.currentMutations.toString()
            ),
            variableWatches = listOf(
                VariableWatch("status", "SORTED", SemanticTone.RESOLVED_MINT),
                VariableWatch("comparisons", accumulator.currentComparisons.toString(), SemanticTone.NEUTRAL),
                VariableWatch("writes", accumulator.currentMutations.toString(), SemanticTone.NEUTRAL)
            ),
            callStack = emptyList(),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · SORTED",
                headline = "All $n elements merged in O(n log n) (${accumulator.currentComparisons} cmp)",
                causalReason = "Guaranteed O(n log n) time across all inputs with stable <= tie-breaking."
            )
        )

        return accumulator.build()
    }

    private fun sortRange(
        initialState: VisualStructureState.ArrayState,
        items: MutableList<ArrayNode>,
        l: Int,
        r: Int,
        depth: Int,
        callStack: MutableList<CallStackFrame>,
        sortedIndices: MutableSet<Int>,
        accumulator: FrameAccumulator
    ) {
        if (l >= r) return

        val stackFrame = CallStackFrame(
            functionName = "mergeSort",
            parameters = mapOf("low" to l.toString(), "high" to r.toString()).toImmutableMap(),
            depth = depth
        )
        callStack.add(0, stackFrame)
        accumulator.updateMaxDepth(callStack.size)

        val mid = l + (r - l) / 2
        val len = r - l + 1
        val splitNote = if (len % 2 == 1) {
            "Odd span [$l..$r] ($len bars): floor mid=$mid gives left half [$l..$mid] the extra bar."
        } else {
            "Even span [$l..$r] ($len bars): split cleanly into [$l..$mid] and [${mid + 1}..$r]."
        }

        // Line 2: Divide step
        if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
            accumulator.emitFrame(
                structureState = initialState.copy(
                    items = items.toImmutableList(),
                    pointers = persistentMapOf("low" to l, "mid" to mid, "high" to r),
                    activeIndices = (l..r).toImmutableSet(),
                    activeSearchRange = l..r,
                    sortedIndices = sortedIndices.toImmutableSet()
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("range", "[$l..$r]", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("mid", mid.toString(), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("depth", callStack.size.toString(), SemanticTone.NEUTRAL)
                ),
                callStack = callStack,
                hapticCue = HapticCue.TICK,
                narrative = StepNarrative(
                    category = StepActionCategory.DIVIDE,
                    phaseTitle = "DIVIDE · [$l..$r]",
                    headline = "Split [$l..$r] at mid = $mid into [$l..$mid] and [${mid + 1}..$r]",
                    causalReason = splitNote,
                    canvasCallouts = persistentListOf(
                        CanvasCallout("SPLIT @ mid=$mid", CalloutAnchor.SingleIndex(mid), SemanticTone.FOCUS_VIOLET)
                    )
                )
            )
        }

        sortRange(initialState, items, l, mid, depth + 1, callStack, sortedIndices, accumulator)
        sortRange(initialState, items, mid + 1, r, depth + 1, callStack, sortedIndices, accumulator)

        mergeRanges(initialState, items, l, mid, r, depth + 1, callStack, sortedIndices, accumulator)

        callStack.removeAt(0)
    }

    private fun mergeRanges(
        initialState: VisualStructureState.ArrayState,
        items: MutableList<ArrayNode>,
        l: Int,
        mid: Int,
        r: Int,
        depth: Int,
        callStack: MutableList<CallStackFrame>,
        sortedIndices: MutableSet<Int>,
        accumulator: FrameAccumulator
    ) {
        val mergeStackFrame = CallStackFrame(
            functionName = "merge",
            parameters = mapOf("low" to l.toString(), "mid" to mid.toString(), "high" to r.toString()).toImmutableMap(),
            depth = depth
        )
        callStack.add(0, mergeStackFrame)
        accumulator.updateMaxDepth(callStack.size)

        val aux = mutableListOf<ArrayNode>()
        var p1 = l
        var p2 = mid + 1

        while (p1 <= mid && p2 <= r) {
            accumulator.incComparisons()
            val leftVal = items[p1].value
            val rightVal = items[p2].value
            val pickLeft = leftVal <= rightVal

            // Line 4: Compare front of left and right halves
            if (items.size <= 25 || accumulator.frameCount < 800) {
                val reason = when {
                    leftVal == rightVal -> "Tie ($leftVal == $rightVal): '<=' picks LEFT half first so original order is preserved (Stable)."
                    pickLeft -> "$leftVal < $rightVal, so stage left front $leftVal into auxiliary row."
                    else -> "$rightVal < $leftVal, so stage right front $rightVal into auxiliary row."
                }
                val wrongHint = if (pickLeft) {
                    "$leftVal <= $rightVal, so the left half element $leftVal is staged first."
                } else {
                    "$rightVal < $leftVal, so the smaller right half element $rightVal must be staged first."
                }

                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items.toImmutableList(),
                        pointers = persistentMapOf("p1" to p1, "p2" to p2),
                        activeIndices = persistentSetOf(p1, p2),
                        activeSearchRange = l..r,
                        auxiliaryItems = aux.toImmutableList(),
                        sortedIndices = sortedIndices.toImmutableSet()
                    ),
                    activeLineIndex = 4,
                    variableWatches = listOf(
                        VariableWatch("left[$p1]", leftVal.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("right[$p2]", rightVal.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("staged", aux.size.toString(), SemanticTone.NEUTRAL)
                    ),
                    callStack = callStack,
                    expectedUserAction = if (pickLeft) ExpectedAction.KeepAndAdvance else ExpectedAction.SwapIndices(p1, p2),
                    narrative = StepNarrative(
                        category = StepActionCategory.COMPARE,
                        phaseTitle = "MERGE [$l..$mid] + [${mid + 1}..$r]",
                        headline = "Compare $leftVal (left) vs $rightVal (right) -> Pick ${if (pickLeft) "Left ($leftVal)" else "Right ($rightVal)"}",
                        causalReason = reason,
                        challengePrompt = "Merging $leftVal (left) vs $rightVal (right). Which front bar stages next?",
                        challengeWrongHint = wrongHint,
                        canvasCallouts = persistentListOf(
                            CanvasCallout(
                                label = if (leftVal == rightVal) "$leftVal == $rightVal · LEFT" else if (pickLeft) "$leftVal < $rightVal · LEFT" else "$rightVal < $leftVal · RIGHT",
                                anchor = CalloutAnchor.PairIndices(p1, p2),
                                tone = SemanticTone.FOCUS_VIOLET
                            )
                        )
                    )
                )
            }

            if (pickLeft) {
                aux.add(items[p1])
                p1++
            } else {
                aux.add(items[p2])
                p2++
            }
        }

        while (p1 <= mid) {
            aux.add(items[p1])
            p1++
        }
        while (p2 <= r) {
            aux.add(items[p2])
            p2++
        }

        // Line 7: Write merged auxiliary staging row back into arr[l..r]
        for (k in aux.indices) {
            val targetIndex = l + k
            items[targetIndex] = aux[k]
            accumulator.incMutations()

            if (l == 0 && r == items.size - 1) {
                sortedIndices.add(targetIndex)
            }

            if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items.toImmutableList(),
                        pointers = persistentMapOf("write" to targetIndex),
                        activeIndices = persistentSetOf(targetIndex),
                        mutatingIndices = persistentSetOf(targetIndex),
                        activeSearchRange = l..r,
                        auxiliaryItems = aux.toImmutableList(),
                        sortedIndices = sortedIndices.toImmutableSet()
                    ),
                    activeLineIndex = 7,
                    variableWatches = listOf(
                        VariableWatch("write", "arr[$targetIndex] = ${aux[k].value}", SemanticTone.MUTATION_CORAL),
                        VariableWatch("range", "[$l..$r]", SemanticTone.FOCUS_VIOLET)
                    ),
                    callStack = callStack,
                    hapticCue = HapticCue.SWAP_THUD,
                    narrative = StepNarrative(
                        category = StepActionCategory.MERGE,
                        phaseTitle = "WRITE BACK · [$l..$r]",
                        headline = "Write staged ${aux[k].value} into arr[$targetIndex]",
                        causalReason = "Copying the sorted auxiliary staging row back locks range [$l..$r] in ascending order.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("WRITE ${aux[k].value}", CalloutAnchor.SingleIndex(targetIndex), SemanticTone.MUTATION_CORAL)
                        )
                    )
                )
            }
        }

        callStack.removeAt(0)
    }
}
