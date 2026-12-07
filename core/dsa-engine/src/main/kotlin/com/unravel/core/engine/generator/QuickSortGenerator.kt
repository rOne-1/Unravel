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
 * Cluster 2: QuickSort Sequence Generator.
 * Lomuto rightmost-pivot partitioning, activeSearchRange [low..high] masking,
 * 1-based maxRecursionDepth tracking (DEFECT-BETA-009 fix), and causal tie-breaker narratives.
 */
class QuickSortGenerator : AlgorithmGenerator<VisualStructureState.ArrayState> {

    override val algorithmId: AlgorithmId = AlgorithmId.QUICK_SORT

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
                    phaseTitle = "QUICKSORT · TRIVIAL",
                    headline = "Array of size $n is already sorted",
                    causalReason = "Base case low >= high requires no partitioning."
                )
            )
            return accumulator.build()
        }

        val callStack = mutableListOf<CallStackFrame>()
        val sortedIndices = mutableSetOf<Int>()

        quickSortRange(initialState, items, 0, n - 1, 1, callStack, sortedIndices, accumulator)

        for (idx in 0 until n) sortedIndices.add(idx)

        // Line 7: Completion frame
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
                "totalSwaps" to accumulator.currentSwaps.toString()
            ),
            variableWatches = listOf(
                VariableWatch("status", "SORTED", SemanticTone.RESOLVED_MINT),
                VariableWatch("comparisons", accumulator.currentComparisons.toString(), SemanticTone.NEUTRAL),
                VariableWatch("swaps", accumulator.currentSwaps.toString(), SemanticTone.NEUTRAL)
            ),
            callStack = emptyList(),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · ALL PIVOTS LOCKED",
                headline = "QuickSort finished (${accumulator.currentComparisons} cmp, ${accumulator.currentSwaps} swaps)",
                causalReason = "Every pivot locked into its permanent sorted index across all recursive partitions."
            )
        )

        return accumulator.build()
    }

    private fun quickSortRange(
        initialState: VisualStructureState.ArrayState,
        items: MutableList<ArrayNode>,
        low: Int,
        high: Int,
        depth: Int,
        callStack: MutableList<CallStackFrame>,
        sortedIndices: MutableSet<Int>,
        accumulator: FrameAccumulator
    ) {
        if (low >= high) {
            if (low == high) sortedIndices.add(low)
            return
        }

        val stackFrame = CallStackFrame(
            functionName = "quickSort",
            parameters = mapOf("low" to low.toString(), "high" to high.toString()).toImmutableMap(),
            depth = depth
        )
        callStack.add(0, stackFrame)
        accumulator.updateMaxDepth(callStack.size)

        val pivotVal = items[high].value

        // Line 2: Select rightmost arr[high] as Lomuto pivot
        if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
            accumulator.emitFrame(
                structureState = initialState.copy(
                    items = items.toImmutableList(),
                    pointers = persistentMapOf("low" to low, "high" to high, "pivot" to high),
                    activeIndices = (low..high).toImmutableSet(),
                    activeSearchRange = low..high,
                    sortedIndices = sortedIndices.toImmutableSet()
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("range", "[$low..$high]", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("pivot", "$pivotVal (idx $high)", SemanticTone.MUTATION_CORAL),
                    VariableWatch("depth", callStack.size.toString(), SemanticTone.NEUTRAL)
                ),
                callStack = callStack,
                hapticCue = HapticCue.TICK,
                narrative = StepNarrative(
                    category = StepActionCategory.DIVIDE,
                    phaseTitle = "PARTITION [$low..$high] · PIVOT = $pivotVal",
                    headline = "Choose rightmost arr[$high] ($pivotVal) as Lomuto pivot",
                    causalReason = "Lomuto convention picks arr[high] as pivot and partitions [$low..$high] into < $pivotVal and >= $pivotVal.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("PIVOT = $pivotVal", CalloutAnchor.SingleIndex(high), SemanticTone.MUTATION_CORAL)
                    )
                )
            )
        }

        val pivotIndex = partitionRange(initialState, items, low, high, callStack, sortedIndices, accumulator)

        quickSortRange(initialState, items, low, pivotIndex - 1, depth + 1, callStack, sortedIndices, accumulator)
        quickSortRange(initialState, items, pivotIndex + 1, high, depth + 1, callStack, sortedIndices, accumulator)

        callStack.removeAt(0)
    }

    private fun partitionRange(
        initialState: VisualStructureState.ArrayState,
        items: MutableList<ArrayNode>,
        low: Int,
        high: Int,
        callStack: MutableList<CallStackFrame>,
        sortedIndices: MutableSet<Int>,
        accumulator: FrameAccumulator
    ): Int {
        val pivot = items[high]
        var i = low - 1

        for (j in low until high) {
            val arrJVal = items[j].value
            accumulator.incComparisons()
            val needsSwap = arrJVal < pivot.value

            // Line 3: Compare arr[j] with pivot
            if (items.size <= 25 || accumulator.frameCount < 800) {
                val pointersMap = mutableMapOf("pivot" to high, "j" to j)
                if (i >= low) pointersMap["i"] = i

                val reason = when {
                    arrJVal < pivot.value -> "$arrJVal < ${pivot.value}, so it belongs in the left partition: advance boundary i to ${i + 1}."
                    arrJVal == pivot.value -> "$arrJVal == ${pivot.value}: strict '< pivot' keeps equals on the right side before pivot locks."
                    else -> "$arrJVal > ${pivot.value}, so it stays in the >= pivot region; advance j without moving i."
                }
                val wrongHint = if (needsSwap) {
                    "$arrJVal < ${pivot.value}, so swap arr[$j] into the left partition boundary at idx ${i + 1}."
                } else {
                    "$arrJVal >= ${pivot.value}, so leave it in the right partition and choose Keep Order."
                }

                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items.toImmutableList(),
                        pointers = pointersMap.toImmutableMap(),
                        activeIndices = persistentSetOf(j, high),
                        activeSearchRange = low..high,
                        sortedIndices = sortedIndices.toImmutableSet()
                    ),
                    activeLineIndex = 3,
                    variableWatches = listOf(
                        VariableWatch("range", "[$low..$high]", SemanticTone.NEUTRAL),
                        VariableWatch("pivot", pivot.value.toString(), SemanticTone.MUTATION_CORAL),
                        VariableWatch("arr[$j]", arrJVal.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("i", i.toString(), SemanticTone.FOCUS_VIOLET)
                    ),
                    callStack = callStack,
                    expectedUserAction = if (needsSwap) ExpectedAction.SwapIndices(i + 1, j) else ExpectedAction.KeepAndAdvance,
                    narrative = StepNarrative(
                        category = StepActionCategory.COMPARE,
                        phaseTitle = "PARTITION [$low..$high] · SCAN j=$j",
                        headline = "Compare $arrJVal (idx $j) with pivot ${pivot.value} -> ${if (needsSwap) "Move Left" else "Keep Right"}",
                        causalReason = reason,
                        challengePrompt = "Compare $arrJVal against pivot ${pivot.value}. Move into left zone or keep right?",
                        challengeWrongHint = wrongHint,
                        canvasCallouts = persistentListOf(
                            CanvasCallout(
                                label = if (needsSwap) "$arrJVal < ${pivot.value} · LEFT" else "$arrJVal >= ${pivot.value} · RIGHT",
                                anchor = CalloutAnchor.PairIndices(j, high),
                                tone = if (needsSwap) SemanticTone.MUTATION_CORAL else SemanticTone.FOCUS_VIOLET
                            )
                        )
                    )
                )
            }

            if (needsSwap) {
                i++
                if (i != j) {
                    val temp = items[i]
                    items[i] = items[j]
                    items[j] = temp
                    accumulator.incSwaps()
                    accumulator.incMutations()

                    // Line 4: Swap arr[i] with arr[j]
                    if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
                        accumulator.emitFrame(
                            structureState = initialState.copy(
                                items = items.toImmutableList(),
                                pointers = persistentMapOf("pivot" to high, "i" to i, "j" to j),
                                activeIndices = persistentSetOf(i, j),
                                mutatingIndices = persistentSetOf(i, j),
                                activeSearchRange = low..high,
                                sortedIndices = sortedIndices.toImmutableSet()
                            ),
                            activeLineIndex = 4,
                            variableWatches = listOf(
                                VariableWatch("swap", "idx $i <-> idx $j", SemanticTone.MUTATION_CORAL),
                                VariableWatch("pivot", pivot.value.toString(), SemanticTone.MUTATION_CORAL)
                            ),
                            callStack = callStack,
                            hapticCue = HapticCue.SWAP_THUD,
                            narrative = StepNarrative(
                                category = StepActionCategory.SWAP,
                                phaseTitle = "PARTITION [$low..$high] · SWAP",
                                headline = "Swapped $arrJVal into left boundary idx $i",
                                causalReason = "Every bar in [$low..$i] is now guaranteed strictly < pivot ${pivot.value}.",
                                canvasCallouts = persistentListOf(
                                    CanvasCallout("SWAP $i <-> $j", CalloutAnchor.PairIndices(i, j), SemanticTone.MUTATION_CORAL)
                                )
                            )
                        )
                    }
                }
            }
        }

        // Line 5-6: Place pivot at final resting slot i + 1 and lock permanently
        val finalPivotIndex = i + 1
        if (finalPivotIndex != high) {
            val temp = items[finalPivotIndex]
            items[finalPivotIndex] = items[high]
            items[high] = temp
            accumulator.incSwaps()
            accumulator.incMutations()
        }

        sortedIndices.add(finalPivotIndex)

        if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
            accumulator.emitFrame(
                structureState = initialState.copy(
                    items = items.toImmutableList(),
                    pointers = persistentMapOf("pivotLocked" to finalPivotIndex),
                    activeIndices = persistentSetOf(finalPivotIndex),
                    mutatingIndices = if (finalPivotIndex != high) persistentSetOf(finalPivotIndex, high) else persistentSetOf(),
                    activeSearchRange = low..high,
                    sortedIndices = sortedIndices.toImmutableSet()
                ),
                activeLineIndex = 5,
                variableWatches = listOf(
                    VariableWatch("pivotLocked", "${pivot.value} @ idx $finalPivotIndex", SemanticTone.RESOLVED_MINT),
                    VariableWatch("leftSub", "[$low..${finalPivotIndex - 1}]", SemanticTone.NEUTRAL),
                    VariableWatch("rightSub", "[${finalPivotIndex + 1}..$high]", SemanticTone.NEUTRAL)
                ),
                callStack = callStack,
                hapticCue = HapticCue.SUCCESS_LOCK,
                narrative = StepNarrative(
                    category = StepActionCategory.INVARIANT_LOCKED,
                    phaseTitle = "PIVOT LOCKED · INDEX $finalPivotIndex",
                    headline = "Pivot ${pivot.value} locked permanently at idx $finalPivotIndex",
                    causalReason = "All bars in [$low..${finalPivotIndex - 1}] are < ${pivot.value} and all bars in [${finalPivotIndex + 1}..$high] are >= ${pivot.value}.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("PIVOT LOCKED", CalloutAnchor.SingleIndex(finalPivotIndex), SemanticTone.RESOLVED_MINT)
                    )
                )
            )
        }

        return finalPivotIndex
    }
}
