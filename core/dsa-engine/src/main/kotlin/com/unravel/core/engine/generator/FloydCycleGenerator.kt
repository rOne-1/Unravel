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

/**
 * Cluster 3: Floyd's Cycle Detection Sequence Generator.
 * Phase 1: Tortoise (+1) & Hare (+2) collision with relative-speed proof narrative.
 * Phase 2: Reset slow to head and advance both at +1 to pinpoint the exact cycle entry node.
 */
class FloydCycleGenerator : AlgorithmGenerator<VisualStructureState.LinkedNodeState> {

    override val algorithmId: AlgorithmId = AlgorithmId.FLOYD_CYCLE

    override fun generateFrames(initialState: VisualStructureState.LinkedNodeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val nodes = initialState.nodes

        if (nodes.isEmpty()) {
            accumulator.emitFrame(
                structureState = initialState,
                activeLineIndex = 1,
                variableWatches = listOf(
                    VariableWatch("head", "null", SemanticTone.NEUTRAL),
                    VariableWatch("hasCycle", "false", SemanticTone.NEUTRAL)
                ),
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "FLOYD'S CYCLE · EMPTY",
                    headline = "List is empty; no cycle possible",
                    causalReason = "An empty linked list has no nodes or back-edges."
                )
            )
            return accumulator.build()
        }

        val nodeMap = nodes.associateBy { it.id.toString() }
        fun labelOf(id: String?): String = id?.let { nodeMap[it]?.value?.let { v -> "Node($v)" } } ?: "null"

        val headId = nodes.first().id.toString()
        var slowId: String? = headId
        var fastId: String? = headId
        var slowIndex = 0
        var turnCount = 0

        // Line 1: slow = head, fast = head
        accumulator.emitFrame(
            structureState = initialState.copy(
                pointers = persistentMapOf("head" to headId, "slow" to headId, "fast" to headId)
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("phase", "1: Detect Cycle", SemanticTone.FOCUS_VIOLET),
                VariableWatch("slow", labelOf(headId), SemanticTone.FOCUS_VIOLET),
                VariableWatch("fast", labelOf(headId), SemanticTone.MUTATION_CORAL)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "PHASE 1 · TORTOISE & HARE",
                headline = "Start slow (+1/turn) and fast (+2/turn) at ${labelOf(headId)}",
                causalReason = "If a loop exists, fast gains +2 - 1 = +1 node per turn on slow and must collide without skipping over it."
            )
        )

        var cycleFound = false

        // Phase 1: Advance slow by 1, fast by 2
        while (fastId != null && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 4) {
            accumulator.incComparisons()
            turnCount++
            val fastNode = nodeMap[fastId]
            val fastNextUuid = fastNode?.nextId
            val fastNextNode = fastNextUuid?.let { nodeMap[it.toString()] }
            val fastNextNextUuid = fastNextNode?.nextId

            if (fastNextUuid == null || fastNextNextUuid == null) {
                // Line 4: Fast reached null -> acyclic list
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        pointers = persistentMapOf("head" to headId, "fast" to (fastNextUuid?.toString() ?: fastId)),
                        isCycleDetected = false
                    ),
                    activeLineIndex = 4,
                    variableWatches = listOf(
                        VariableWatch("fast.next", "null", SemanticTone.RESOLVED_MINT),
                        VariableWatch("hasCycle", "false", SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.TICK,
                    narrative = StepNarrative(
                        category = StepActionCategory.TERMINATED,
                        phaseTitle = "ACYCLIC · TAIL REACHED",
                        headline = "Fast pointer hit null after $turnCount turns -> No cycle",
                        causalReason = "A cyclic list has no null next pointer; hitting null proves the chain terminates cleanly."
                    )
                )
                break
            }

            val slowNode = nodeMap[slowId]
            slowId = slowNode?.nextId?.toString()
            slowIndex++
            fastId = fastNextNextUuid.toString()

            val pointersMap = persistentMapOf(
                "head" to headId,
                "slow" to (slowId ?: headId),
                "fast" to fastId
            )

            // Line 2: slow = slow.next, fast = fast.next.next
            accumulator.emitFrame(
                structureState = initialState.copy(
                    pointers = pointersMap,
                    activeLinkIds = persistentSetOf(
                        "${slowNode?.id}->${slowId ?: "null"}",
                        "${fastNode.id}->$fastNextUuid",
                        "$fastNextUuid->$fastId"
                    ),
                    isCycleDetected = false
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("phase", "1: Detect", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("slow (+1)", labelOf(slowId), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("fast (+2)", labelOf(fastId), SemanticTone.MUTATION_CORAL)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.MovePointer("slow", slowIndex),
                narrative = StepNarrative(
                    category = StepActionCategory.POINTER_ADVANCE,
                    phaseTitle = "PHASE 1 · TURN $turnCount",
                    headline = "slow -> ${labelOf(slowId)} (+1) · fast -> ${labelOf(fastId)} (+2)",
                    causalReason = "Fast cannot jump over slow inside a loop because relative speed is +2 - 1 = +1 node per turn, closing the gap by 1.",
                    challengePrompt = "Advance slow (+1) to ${labelOf(slowId)} while fast leaps +2 to ${labelOf(fastId)}.",
                    challengeWrongHint = "In Phase 1, slow moves exactly 1 link forward each turn (step $slowIndex)."
                )
            )

            // Line 3: if (slow == fast) -> Phase 1 Collision
            if (slowId != null && slowId == fastId) {
                cycleFound = true
                accumulator.emitFrame(
                    structureState = initialState.copy(
                        pointers = pointersMap,
                        lockedNodeIds = persistentSetOf(slowId),
                        isCycleDetected = true
                    ),
                    activeLineIndex = 3,
                    variableWatches = listOf(
                        VariableWatch("phase", "1: Collision", SemanticTone.RESOLVED_MINT),
                        VariableWatch("meetingNode", labelOf(slowId), SemanticTone.RESOLVED_MINT),
                        VariableWatch("hasCycle", "true", SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.SUCCESS_LOCK,
                    narrative = StepNarrative(
                        category = StepActionCategory.INVARIANT_LOCKED,
                        phaseTitle = "CYCLE CONFIRMED · COLLISION",
                        headline = "slow == fast at ${labelOf(slowId)} -> Loop proved!",
                        causalReason = "Fast lapped slow inside the cycle. Now enter Phase 2 to pinpoint the exact cycle entry node.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("COLLISION", CalloutAnchor.NodeId(slowId), SemanticTone.RESOLVED_MINT)
                        )
                    )
                )
                break
            }
        }

        if (!cycleFound) {
            accumulator.emitFrame(
                structureState = initialState.copy(
                    pointers = persistentMapOf("head" to headId),
                    isCycleDetected = false
                ),
                activeLineIndex = 4,
                variableWatches = listOf(
                    VariableWatch("hasCycle", "false", SemanticTone.RESOLVED_MINT),
                    VariableWatch("comparisons", accumulator.currentComparisons.toString(), SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.NONE,
                narrative = StepNarrative(
                    category = StepActionCategory.TERMINATED,
                    phaseTitle = "COMPLETE · NO CYCLE",
                    headline = "No cycle detected in ${nodes.size}-node list",
                    causalReason = "Verified acyclic structure in O(n) time and O(1) space."
                )
            )
            return accumulator.build()
        }

        // Phase 2: Reset slow to head and advance both at +1 speed
        slowId = headId
        slowIndex = 0

        // Line 5: slow = head
        accumulator.emitFrame(
            structureState = initialState.copy(
                pointers = persistentMapOf("head" to headId, "slow" to headId, "fast" to (fastId ?: headId)),
                isCycleDetected = true
            ),
            activeLineIndex = 5,
            variableWatches = listOf(
                VariableWatch("phase", "2: Find Entry", SemanticTone.FOCUS_VIOLET),
                VariableWatch("slow", labelOf(headId), SemanticTone.FOCUS_VIOLET),
                VariableWatch("fast", labelOf(fastId), SemanticTone.MUTATION_CORAL)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "PHASE 2 · LOCATE CYCLE ENTRY",
                headline = "Reset slow to head (${labelOf(headId)}), keep fast at ${labelOf(fastId)}",
                causalReason = "By Floyd's distance identity, head-to-entry equals collision-to-entry (mod loop), so +1/+1 steps meet at entry."
            )
        )

        while (slowId != null && fastId != null && slowId != fastId && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 2) {
            accumulator.incComparisons()
            slowId = nodeMap[slowId]?.nextId?.toString()
            fastId = nodeMap[fastId]?.nextId?.toString()
            slowIndex++

            val pointersMap = persistentMapOf(
                "head" to headId,
                "slow" to (slowId ?: headId),
                "fast" to (fastId ?: headId)
            )

            // Line 6: slow = slow.next, fast = fast.next
            accumulator.emitFrame(
                structureState = initialState.copy(
                    pointers = pointersMap,
                    isCycleDetected = true
                ),
                activeLineIndex = 6,
                variableWatches = listOf(
                    VariableWatch("phase", "2: Find Entry", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("slow (+1)", labelOf(slowId), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("fast (+1)", labelOf(fastId), SemanticTone.MUTATION_CORAL)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.MovePointer("slow", slowIndex),
                narrative = StepNarrative(
                    category = StepActionCategory.POINTER_ADVANCE,
                    phaseTitle = "PHASE 2 · SYNC +1/+1",
                    headline = "Both step +1: slow -> ${labelOf(slowId)}, fast -> ${labelOf(fastId)}",
                    causalReason = "Advancing both pointers at equal +1 speed converges directly onto the cycle entry node.",
                    challengePrompt = "Advance slow +1 to ${labelOf(slowId)} in Phase 2.",
                    challengeWrongHint = "In Phase 2, both slow and fast move 1 link per turn (step $slowIndex)."
                )
            )
        }

        // Line 6: Cycle entrance located
        val cycleEntryNodeId = slowId ?: headId
        accumulator.emitFrame(
            structureState = initialState.copy(
                pointers = persistentMapOf(
                    "head" to headId,
                    "cycleEntry" to cycleEntryNodeId,
                    "slow" to cycleEntryNodeId,
                    "fast" to cycleEntryNodeId
                ),
                lockedNodeIds = persistentSetOf(cycleEntryNodeId),
                isCycleDetected = true
            ),
            activeLineIndex = 6,
            variableWatches = listOf(
                VariableWatch("cycleEntry", labelOf(cycleEntryNodeId), SemanticTone.RESOLVED_MINT),
                VariableWatch("hasCycle", "true", SemanticTone.RESOLVED_MINT)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · ENTRY LOCKED",
                headline = "Cycle entry pinpointed at ${labelOf(cycleEntryNodeId)}",
                causalReason = "slow and fast met at the exact first node of the loop in O(n) time and O(1) space.",
                canvasCallouts = persistentListOf(
                    CanvasCallout("CYCLE ENTRY", CalloutAnchor.NodeId(cycleEntryNodeId), SemanticTone.RESOLVED_MINT)
                )
            )
        )

        return accumulator.build()
    }
}
