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
 * Cluster 2: Insertion Sort Sequence Generator.
 * Lifted key extraction, shifting taller prefix bars right, strict '>' stability stop, and insertion lock.
 */
class InsertionSortGenerator : AlgorithmGenerator<VisualStructureState.ArrayState> {

    override val algorithmId: AlgorithmId = AlgorithmId.INSERTION_SORT

    override fun generateFrames(initialState: VisualStructureState.ArrayState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val items = initialState.items.toMutableList()
        val n = items.size

        if (n < 2) {
            accumulator.emitFrame(
                structureState = initialState.copy(sortedIndices = items.indices.toImmutableSet()),
                activeLineIndex = 6,
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "INSERTION SORT · TRIVIAL",
                    headline = "Array of size $n is already sorted",
                    causalReason = "A single element is trivially sorted relative to itself."
                )
            )
            return accumulator.build()
        }

        val sortedIndices = mutableSetOf(0)

        // Line 1: Initial trivially sorted prefix [0..0]
        accumulator.emitFrame(
            structureState = initialState.copy(
                items = items.toImmutableList(),
                sortedIndices = sortedIndices.toImmutableSet()
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("n", n.toString(), SemanticTone.NEUTRAL),
                VariableWatch("prefix", "[0..0]", SemanticTone.RESOLVED_MINT)
            ),
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "SETUP · SORTED PREFIX [0..0]",
                headline = "Index 0 (${items[0].value}) starts as a sorted 1-card hand",
                causalReason = "Insertion Sort grows the sorted prefix left-to-right by inserting each next bar into place."
            )
        )

        for (i in 1 until n) {
            val key = items[i]
            var j = i - 1

            // Line 2: Lift key = arr[i]
            if (n <= 25 || accumulator.frameCount < 800) {
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items.toImmutableList(),
                        pointers = persistentMapOf("i" to i, "key" to i),
                        activeIndices = persistentSetOf(i),
                        sortedIndices = sortedIndices.toImmutableSet()
                    ),
                    activeLineIndex = 2,
                    variableWatches = listOf(
                        VariableWatch("i", i.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("key", key.value.toString(), SemanticTone.MUTATION_CORAL),
                        VariableWatch("prefix", "[0..${i - 1}]", SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.TICK,
                    narrative = StepNarrative(
                        category = StepActionCategory.SETUP,
                        phaseTitle = "LIFT KEY · i = $i",
                        headline = "Lift key = ${key.value} from idx $i to insert into [0..${i - 1}]",
                        causalReason = "Scan leftwards through sorted prefix [0..${i - 1}] to open key's exact sorted slot.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("KEY = ${key.value}", CalloutAnchor.SingleIndex(i), SemanticTone.MUTATION_CORAL)
                        )
                    )
                )
            }

            var shifted = false
            while (j >= 0) {
                accumulator.incComparisons()
                val arrJVal = items[j].value
                val needsShift = arrJVal > key.value

                // Line 3: Compare arr[j] with key
                if (n <= 25 || accumulator.frameCount < 800) {
                    val reason = when {
                        arrJVal > key.value -> "$arrJVal > ${key.value}: taller bar must shift right to idx ${j + 1} to make room for key."
                        arrJVal == key.value -> "$arrJVal == ${key.value}: strict '>' stops shifting here, placing new ${key.value} right of equal (Stable)."
                        else -> "$arrJVal < ${key.value}: all bars at [0..$j] are <= key, so key belongs at idx ${j + 1}."
                    }
                    val wrongHint = if (needsShift) {
                        "$arrJVal > ${key.value}, so shift arr[$j] ($arrJVal) right into slot ${j + 1}."
                    } else {
                        "$arrJVal <= ${key.value}: stop shifting to keep sorted order and stability."
                    }

                    accumulator.emitFrame(
                        structureState = initialState.copy(
                            items = items.toImmutableList(),
                            pointers = persistentMapOf("j" to j, "key" to j + 1),
                            activeIndices = persistentSetOf(j, j + 1),
                            sortedIndices = sortedIndices.toImmutableSet()
                        ),
                        activeLineIndex = 3,
                        variableWatches = listOf(
                            VariableWatch("j", j.toString(), SemanticTone.FOCUS_VIOLET),
                            VariableWatch("arr[$j]", arrJVal.toString(), SemanticTone.FOCUS_VIOLET),
                            VariableWatch("key", key.value.toString(), SemanticTone.MUTATION_CORAL)
                        ),
                        expectedUserAction = if (needsShift) ExpectedAction.SwapIndices(j, j + 1) else ExpectedAction.KeepAndAdvance,
                        narrative = StepNarrative(
                            category = StepActionCategory.COMPARE,
                            phaseTitle = "SCAN PREFIX · KEY = ${key.value}",
                            headline = "Compare arr[$j] ($arrJVal) vs key (${key.value}) -> ${if (needsShift) "Shift Right" else "Stop & Drop"}",
                            causalReason = reason,
                            challengePrompt = "arr[$j] is $arrJVal and key is ${key.value}. Shift right or drop key at ${j + 1}?",
                            challengeWrongHint = wrongHint,
                            canvasCallouts = persistentListOf(
                                CanvasCallout(
                                    label = if (needsShift) "$arrJVal > ${key.value} · SHIFT" else "$arrJVal <= ${key.value} · STOP",
                                    anchor = CalloutAnchor.PairIndices(j, j + 1),
                                    tone = if (needsShift) SemanticTone.MUTATION_CORAL else SemanticTone.RESOLVED_MINT
                                )
                            )
                        )
                    )
                }

                if (!needsShift) break

                // Line 4: Shift element right
                items[j + 1] = items[j]
                shifted = true
                accumulator.incMutations()

                if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
                    accumulator.emitFrame(
                        structureState = initialState.copy(
                            items = items.toImmutableList(),
                            pointers = persistentMapOf("j" to j, "slot" to j + 1),
                            activeIndices = persistentSetOf(j, j + 1),
                            mutatingIndices = persistentSetOf(j, j + 1),
                            sortedIndices = sortedIndices.toImmutableSet()
                        ),
                        activeLineIndex = 4,
                        variableWatches = listOf(
                            VariableWatch("shift", "$arrJVal -> idx ${j + 1}", SemanticTone.MUTATION_CORAL),
                            VariableWatch("key", key.value.toString(), SemanticTone.FOCUS_VIOLET)
                        ),
                        hapticCue = HapticCue.SWAP_THUD,
                        narrative = StepNarrative(
                            category = StepActionCategory.WRITE,
                            phaseTitle = "SHIFT RIGHT · KEY = ${key.value}",
                            headline = "Shifted $arrJVal from idx $j to idx ${j + 1}",
                            causalReason = "Opening slot $j so we can continue checking earlier elements in [0..${j - 1}]."
                        )
                    )
                }

                j--
            }

            // Line 5: Drop key into opened gap j + 1
            val dropIndex = j + 1
            items[dropIndex] = key
            if (shifted) accumulator.incMutations()

            for (k in 0..i) sortedIndices.add(k)

            if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        items = items.toImmutableList(),
                        pointers = persistentMapOf("inserted" to dropIndex),
                        activeIndices = persistentSetOf(dropIndex),
                        sortedIndices = sortedIndices.toImmutableSet()
                    ),
                    activeLineIndex = 5,
                    variableWatches = listOf(
                        VariableWatch("key", key.value.toString(), SemanticTone.RESOLVED_MINT),
                        VariableWatch("insertedAt", dropIndex.toString(), SemanticTone.RESOLVED_MINT),
                        VariableWatch("prefix", "[0..$i]", SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.SUCCESS_LOCK,
                    narrative = StepNarrative(
                        category = StepActionCategory.INVARIANT_LOCKED,
                        phaseTitle = "PREFIX [0..$i] SORTED",
                        headline = "Inserted key ${key.value} at idx $dropIndex",
                        causalReason = "Subarray [0..$i] is now sorted ascending with stability preserved.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("DROP ${key.value}", CalloutAnchor.SingleIndex(dropIndex), SemanticTone.RESOLVED_MINT)
                        )
                    )
                )
            }
        }

        // Line 6: Final sorted array
        for (idx in 0 until n) sortedIndices.add(idx)

        accumulator.emitFrame(
            structureState = initialState.copy(
                items = items.toImmutableList(),
                sortedIndices = sortedIndices.toImmutableSet()
            ),
            activeLineIndex = 6,
            variables = mapOf(
                "status" to "SORTED",
                "totalComparisons" to accumulator.currentComparisons.toString(),
                "totalMutations" to accumulator.currentMutations.toString()
            ),
            variableWatches = listOf(
                VariableWatch("status", "SORTED", SemanticTone.RESOLVED_MINT),
                VariableWatch("comparisons", accumulator.currentComparisons.toString(), SemanticTone.NEUTRAL),
                VariableWatch("shifts", accumulator.currentMutations.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · SORTED",
                headline = "All $n elements sorted (${accumulator.currentComparisons} cmp, ${accumulator.currentMutations} writes)",
                causalReason = "Every bar has been inserted into its exact stable position in the sorted prefix."
            )
        )

        return accumulator.build()
    }
}
