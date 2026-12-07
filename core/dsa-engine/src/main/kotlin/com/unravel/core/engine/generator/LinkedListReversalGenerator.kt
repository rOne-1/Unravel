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
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet

/**
 * Cluster 3: Linked List Reversal Sequence Generator.
 * In-place 3-pointer reversal populating severedLinkIds during pointer flip,
 * human-readable variable watches (zero UUID leaks), and order-of-operations narratives.
 */
class LinkedListReversalGenerator : AlgorithmGenerator<VisualStructureState.LinkedNodeState> {

    override val algorithmId: AlgorithmId = AlgorithmId.LINKED_LIST_REVERSAL

    override fun generateFrames(initialState: VisualStructureState.LinkedNodeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val originalNodes = initialState.nodes

        if (originalNodes.isEmpty()) {
            accumulator.emitFrame(
                structureState = initialState,
                activeLineIndex = 1,
                variableWatches = listOf(
                    VariableWatch("head", "null", SemanticTone.NEUTRAL),
                    VariableWatch("curr", "null", SemanticTone.NEUTRAL)
                ),
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "REVERSAL · EMPTY LIST",
                    headline = "List is empty; nothing to reverse",
                    causalReason = "An empty linked list is trivially its own reverse."
                )
            )
            return accumulator.build()
        }

        val nodeMap = originalNodes.associateBy { it.id.toString() }.toMutableMap()
        fun labelOf(id: String?): String = id?.let { nodeMap[it]?.value?.let { v -> "Node($v)" } } ?: "null"

        var prevId: String? = null
        var currId: String? = originalNodes.first().id.toString()
        var nodeIndex = 0

        // Line 1: Initialize prev = null, curr = head
        accumulator.emitFrame(
            structureState = initialState.copy(
                pointers = persistentMapOf("head" to currId!!, "curr" to currId)
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("prev", "null", SemanticTone.NEUTRAL),
                VariableWatch("curr", labelOf(currId), SemanticTone.FOCUS_VIOLET),
                VariableWatch("mutations", "0", SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "SETUP · 3-POINTER REVERSAL",
                headline = "Set prev = null and curr = ${labelOf(currId)}",
                causalReason = "Three moving pointers (prev, curr, next) reverse all links in O(1) extra memory."
            )
        )

        while (currId != null && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
            accumulator.incComparisons()
            val currNode = nodeMap[currId] ?: break
            val nextUuid = currNode.nextId
            val nextId = nextUuid?.toString()
            val currLabel = "Node(${currNode.value})"
            val prevLabel = labelOf(prevId)
            val nextLabel = labelOf(nextId)

            val basePointers = mutableMapOf<String, String>("curr" to currId)
            prevId?.let { basePointers["prev"] = it }
            nextId?.let { basePointers["next"] = it }

            // Line 2: Save next = curr.next BEFORE rewiring
            val activeLinks = if (nextId != null) persistentSetOf("$currId->$nextId") else persistentSetOf()
            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = nodeMap.values.toImmutableList(),
                    pointers = basePointers.toImmutableMap(),
                    activeLinkIds = activeLinks,
                    isCycleDetected = false
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("prev", prevLabel, SemanticTone.NEUTRAL),
                    VariableWatch("curr", currLabel, SemanticTone.FOCUS_VIOLET),
                    VariableWatch("next", nextLabel, SemanticTone.FOCUS_VIOLET)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.RewirePointer(
                    fromNodeId = currId,
                    newTargetNodeId = prevId
                ),
                narrative = StepNarrative(
                    category = StepActionCategory.POINTER_ADVANCE,
                    phaseTitle = "SAVE NEXT · $currLabel",
                    headline = "Hold next = $nextLabel before flipping $currLabel.next -> $prevLabel",
                    causalReason = if (nextId != null) {
                        "Saving next = $nextLabel first prevents orphaning the rest of the chain when $currLabel.next is severed."
                    } else {
                        "$currLabel is the original tail (next = null); ready to flip its link to $prevLabel."
                    },
                    challengePrompt = "next ($nextLabel) is safely held. Rewire $currLabel.next to point to $prevLabel.",
                    challengeWrongHint = "To reverse the arrow in-place, point $currLabel.next backwards to prev ($prevLabel).",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("next = $nextLabel", CalloutAnchor.NodeId(currId), SemanticTone.FOCUS_VIOLET)
                    )
                )
            )

            // Line 3: Sever old forward link and rewire curr.next = prev
            accumulator.incMutations()
            val prevUuid = prevId?.let { idStr -> nodeMap[idStr]?.id }
            val updatedCurrNode = currNode.copy(
                nextId = prevUuid,
                prevId = nextUuid
            )
            nodeMap[currId] = updatedCurrNode

            val severedLinks = if (nextId != null) persistentSetOf("$currId->$nextId") else persistentSetOf()
            val mutatingLinks = persistentSetOf("$currId->${prevId ?: "null"}")
            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = nodeMap.values.toImmutableList(),
                    pointers = basePointers.toImmutableMap(),
                    mutatingLinkIds = mutatingLinks,
                    severedLinkIds = severedLinks,
                    isCycleDetected = false
                ),
                activeLineIndex = 3,
                variableWatches = listOf(
                    VariableWatch("curr.next", prevLabel, SemanticTone.MUTATION_CORAL),
                    VariableWatch("savedNext", nextLabel, SemanticTone.FOCUS_VIOLET),
                    VariableWatch("mutations", accumulator.currentMutations.toString(), SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.SWAP_THUD,
                narrative = StepNarrative(
                    category = StepActionCategory.SWAP,
                    phaseTitle = "REWIRE · $currLabel.next -> $prevLabel",
                    headline = "Severed $currLabel -> $nextLabel and flipped $currLabel.next -> $prevLabel",
                    causalReason = "All nodes up through $currLabel now form a reversed prefix chain.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("next -> $prevLabel", CalloutAnchor.NodeId(currId), SemanticTone.MUTATION_CORAL)
                    )
                )
            )

            // Line 4: Advance prev = curr and curr = next
            nodeIndex++
            val afterCurrPointers = mutableMapOf<String, String>("prev" to currId)
            nextId?.let { afterCurrPointers["curr"] = it }
            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = nodeMap.values.toImmutableList(),
                    pointers = afterCurrPointers.toImmutableMap(),
                    isCycleDetected = false
                ),
                activeLineIndex = 4,
                variableWatches = listOf(
                    VariableWatch("prev", currLabel, SemanticTone.RESOLVED_MINT),
                    VariableWatch("curr", nextLabel, SemanticTone.FOCUS_VIOLET)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.MovePointer("curr", nodeIndex),
                narrative = StepNarrative(
                    category = StepActionCategory.POINTER_ADVANCE,
                    phaseTitle = "ADVANCE · STEP $nodeIndex",
                    headline = "Advance prev -> $currLabel and curr -> $nextLabel",
                    causalReason = "Sliding both pointers one node forward prepares the next unreversed node.",
                    challengePrompt = "Advance curr forward along the saved next link to $nextLabel.",
                    challengeWrongHint = "Move curr to the saved next position (index $nodeIndex)."
                )
            )

            prevId = currId
            currId = nextId
        }

        // Line 5: return prev (new head)
        val finalHeadId = prevId ?: originalNodes.first().id.toString()
        val allNodeIds = originalNodes.map { it.id.toString() }.toImmutableSet()
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(
                nodes = nodeMap.values.toImmutableList(),
                pointers = persistentMapOf("head" to finalHeadId),
                lockedNodeIds = allNodeIds,
                isCycleDetected = false
            ),
            activeLineIndex = 5,
            variableWatches = listOf(
                VariableWatch("newHead", labelOf(finalHeadId), SemanticTone.RESOLVED_MINT),
                VariableWatch("mutations", accumulator.currentMutations.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · REVERSED",
                headline = "Reversal complete: new head is ${labelOf(finalHeadId)}",
                causalReason = "All ${originalNodes.size} links were reversed in-place in O(n) time and O(1) space."
            )
        )

        return accumulator.build()
    }
}
