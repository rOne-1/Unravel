package com.unravel.core.engine.generator

import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.CalloutAnchor
import com.unravel.core.engine.model.CanvasCallout
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.HapticCue
import com.unravel.core.engine.model.LinkedNode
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
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Cluster 3: Stack & Queue Sequence Generator.
 * Supports selectable sub-variants (`stack_lifo` and `queue_fifo`, JC-44) while preserving
 * combined 1-arg default execution for full backward compatibility.
 */
class StackQueueGenerator : AlgorithmGenerator<VisualStructureState.LinkedNodeState> {

    override val algorithmId: AlgorithmId = AlgorithmId.STACK_QUEUE_LIFO_FIFO

    @OptIn(ExperimentalUuidApi::class)
    override fun generateFrames(initialState: VisualStructureState.LinkedNodeState): ImmutableList<AlgorithmFrame> =
        generateCombinedFrames(initialState)

    @OptIn(ExperimentalUuidApi::class)
    override fun generateFrames(
        initialState: VisualStructureState.LinkedNodeState,
        variantId: String
    ): ImmutableList<AlgorithmFrame> {
        return when (variantId) {
            "stack_lifo" -> generateStackOnly(initialState)
            "queue_fifo" -> generateQueueOnly(initialState)
            else -> generateStackOnly(initialState)
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun generateStackOnly(initialState: VisualStructureState.LinkedNodeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val inputValues = if (initialState.nodes.isNotEmpty()) {
            initialState.nodes.map { it.value }
        } else {
            listOf(10, 20, 30, 40)
        }
        val stackNodes = mutableListOf<LinkedNode>()

        // Line 1: Init empty Stack
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(nodes = persistentListOf()),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("mode", "Stack (LIFO)", SemanticTone.FOCUS_VIOLET),
                VariableWatch("size", "0", SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "STACK (LIFO) · INIT",
                headline = "Initialize empty Stack (top = null)",
                causalReason = "A Stack enforces Last-In-First-Out: all pushes and pops happen strictly at the top pointer."
            )
        )

        // Lines 2-3: Push items onto top
        for (i in 0 until minOf(inputValues.size, 4)) {
            val value = inputValues[i]
            val newNodeId = Uuid.random()
            val oldTopId = stackNodes.firstOrNull()?.id
            val newNode = LinkedNode(id = newNodeId, value = value, nextId = oldTopId, prevId = null)
            if (stackNodes.isNotEmpty()) {
                stackNodes[0] = stackNodes[0].copy(prevId = newNodeId)
            }
            stackNodes.add(0, newNode)
            accumulator.incMutations()

            val topIdStr = newNodeId.toString()
            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = stackNodes.toImmutableList(),
                    pointers = persistentMapOf("top" to topIdStr),
                    activeLinkIds = if (oldTopId != null) persistentSetOf("$topIdStr->$oldTopId") else persistentSetOf()
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("op", "push($value)", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("top", "Node($value)", SemanticTone.RESOLVED_MINT),
                    VariableWatch("size", stackNodes.size.toString(), SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.MovePointer("top", stackNodes.size - 1),
                narrative = StepNarrative(
                    category = StepActionCategory.ENQUEUE_PUSH,
                    phaseTitle = "STACK · PUSH($value)",
                    headline = "Push $value onto top of Stack (size = ${stackNodes.size})",
                    causalReason = "Linking new node above current top runs in O(1) without traversing the rest of the stack.",
                    challengePrompt = "Pushing $value updates top to the newly added node.",
                    challengeWrongHint = "Every push moves top to the newest element (index ${stackNodes.size - 1}).",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("PUSH $value", CalloutAnchor.NodeId(topIdStr), SemanticTone.FOCUS_VIOLET)
                    )
                )
            )
        }

        // Lines 4-5: Pop 2 elements to demonstrate LIFO order clearly
        val popCount = minOf(2, stackNodes.size)
        for (p in 0 until popCount) {
            val poppedNode = stackNodes.removeAt(0)
            accumulator.incMutations()
            val newTopNode = stackNodes.firstOrNull()
            if (newTopNode != null) {
                stackNodes[0] = newTopNode.copy(prevId = null)
            }
            val popPointers = if (newTopNode != null) persistentMapOf("top" to newTopNode.id.toString()) else persistentMapOf()

            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = stackNodes.toImmutableList(),
                    pointers = popPointers,
                    mutatingLinkIds = persistentSetOf("${poppedNode.id}->${newTopNode?.id ?: "null"}"),
                    severedLinkIds = if (newTopNode != null) persistentSetOf("${poppedNode.id}->${newTopNode.id}") else persistentSetOf()
                ),
                activeLineIndex = 5,
                variables = mapOf("invariant" to "Popped element is most recently pushed (LIFO)"),
                variableWatches = listOf(
                    VariableWatch("op", "pop() -> ${poppedNode.value}", SemanticTone.MUTATION_CORAL),
                    VariableWatch("newTop", newTopNode?.let { "Node(${it.value})" } ?: "null", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("size", stackNodes.size.toString(), SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.SWAP_THUD,
                expectedUserAction = ExpectedAction.RewirePointer(poppedNode.id.toString(), newTopNode?.id?.toString()),
                narrative = StepNarrative(
                    category = StepActionCategory.DEQUEUE_POP,
                    phaseTitle = "STACK · POP() -> ${poppedNode.value}",
                    headline = "Popped ${poppedNode.value} from top (LIFO: newest out first)",
                    causalReason = "${poppedNode.value} was the most recently pushed value; detaching top exposes ${newTopNode?.value ?: "null"} in O(1).",
                    challengePrompt = "Pop removes the top node (${poppedNode.value}). Point top to ${newTopNode?.value ?: "null"}.",
                    challengeWrongHint = "LIFO pops strictly from the top pointer, moving top to ${newTopNode?.value ?: "null"}."
                )
            )
        }

        // Line 6: Complete
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(
                nodes = stackNodes.toImmutableList(),
                pointers = stackNodes.firstOrNull()?.let { persistentMapOf("top" to it.id.toString()) } ?: persistentMapOf(),
                lockedNodeIds = stackNodes.map { it.id.toString() }.toImmutableSet()
            ),
            activeLineIndex = 6,
            variableWatches = listOf(
                VariableWatch("status", "LIFO Verified", SemanticTone.RESOLVED_MINT),
                VariableWatch("remaining", stackNodes.size.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "STACK · COMPLETE",
                headline = "LIFO invariant confirmed: newest values exited first",
                causalReason = "All push and pop operations mutated only the top pointer in O(1) time."
            )
        )
        return accumulator.build()
    }

    @OptIn(ExperimentalUuidApi::class)
    private fun generateQueueOnly(initialState: VisualStructureState.LinkedNodeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val inputValues = if (initialState.nodes.isNotEmpty()) {
            initialState.nodes.map { it.value }
        } else {
            listOf(10, 20, 30, 40)
        }
        val queueNodes = mutableListOf<LinkedNode>()

        // Line 1: Init empty Queue
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(nodes = persistentListOf()),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("mode", "Queue (FIFO)", SemanticTone.FOCUS_VIOLET),
                VariableWatch("size", "0", SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "QUEUE (FIFO) · INIT",
                headline = "Initialize empty Queue (head = null, tail = null)",
                causalReason = "A Queue enforces First-In-First-Out: new nodes enqueue at tail and oldest nodes dequeue from head."
            )
        )

        // Lines 2-3: Enqueue items at tail
        for (i in 0 until minOf(inputValues.size, 4)) {
            val value = inputValues[i]
            val newNodeId = Uuid.random()
            val oldTail = queueNodes.lastOrNull()
            val newNode = LinkedNode(id = newNodeId, value = value, nextId = null, prevId = oldTail?.id)
            if (oldTail != null) {
                queueNodes[queueNodes.lastIndex] = oldTail.copy(nextId = newNodeId)
            }
            queueNodes.add(newNode)
            accumulator.incMutations()

            val headIdStr = queueNodes.first().id.toString()
            val tailIdStr = newNodeId.toString()
            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = queueNodes.toImmutableList(),
                    pointers = persistentMapOf("head" to headIdStr, "tail" to tailIdStr),
                    activeLinkIds = if (oldTail != null) persistentSetOf("${oldTail.id}->$tailIdStr") else persistentSetOf()
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("op", "enqueue($value)", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("head", "Node(${queueNodes.first().value})", SemanticTone.RESOLVED_MINT),
                    VariableWatch("tail", "Node($value)", SemanticTone.FOCUS_VIOLET)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.MovePointer("tail", queueNodes.size - 1),
                narrative = StepNarrative(
                    category = StepActionCategory.ENQUEUE_PUSH,
                    phaseTitle = "QUEUE · ENQUEUE($value)",
                    headline = "Enqueue $value at tail (size = ${queueNodes.size})",
                    causalReason = "Appending after tail runs in O(1) while preserving oldest arrival ${queueNodes.first().value} at head.",
                    challengePrompt = "Enqueue appends $value to the back of the queue (tail index ${queueNodes.size - 1}).",
                    challengeWrongHint = "Queue insertions always advance tail to the newest element (index ${queueNodes.size - 1}).",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("ENQUEUE $value", CalloutAnchor.NodeId(tailIdStr), SemanticTone.FOCUS_VIOLET)
                    )
                )
            )
        }

        // Lines 4-5: Dequeue 2 elements from head
        val deqCount = minOf(2, queueNodes.size)
        for (d in 0 until deqCount) {
            val dequeuedNode = queueNodes.removeAt(0)
            accumulator.incMutations()
            val newHeadNode = queueNodes.firstOrNull()
            if (newHeadNode != null) {
                queueNodes[0] = newHeadNode.copy(prevId = null)
            }
            val deqPointers = if (newHeadNode != null) {
                persistentMapOf("head" to newHeadNode.id.toString(), "tail" to queueNodes.last().id.toString())
            } else {
                persistentMapOf()
            }

            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = queueNodes.toImmutableList(),
                    pointers = deqPointers,
                    mutatingLinkIds = persistentSetOf("${dequeuedNode.id}->${newHeadNode?.id ?: "null"}"),
                    severedLinkIds = if (newHeadNode != null) persistentSetOf("${dequeuedNode.id}->${newHeadNode.id}") else persistentSetOf()
                ),
                activeLineIndex = 5,
                variables = mapOf("invariant" to "Dequeued element is earliest enqueued (FIFO)"),
                variableWatches = listOf(
                    VariableWatch("op", "dequeue() -> ${dequeuedNode.value}", SemanticTone.MUTATION_CORAL),
                    VariableWatch("newHead", newHeadNode?.let { "Node(${it.value})" } ?: "null", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("size", queueNodes.size.toString(), SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.SWAP_THUD,
                expectedUserAction = ExpectedAction.RewirePointer(dequeuedNode.id.toString(), newHeadNode?.id?.toString()),
                narrative = StepNarrative(
                    category = StepActionCategory.DEQUEUE_POP,
                    phaseTitle = "QUEUE · DEQUEUE() -> ${dequeuedNode.value}",
                    headline = "Dequeued ${dequeuedNode.value} from head (FIFO: oldest out first)",
                    causalReason = "${dequeuedNode.value} waited longest in the queue; detaching head advances head to ${newHeadNode?.value ?: "null"} in O(1).",
                    challengePrompt = "Dequeue removes the front node (${dequeuedNode.value}). Advance head to ${newHeadNode?.value ?: "null"}.",
                    challengeWrongHint = "FIFO removes strictly from head (oldest arrival), advancing head to ${newHeadNode?.value ?: "null"}."
                )
            )
        }

        // Line 6: Complete
        val finalPointers = if (queueNodes.isNotEmpty()) {
            persistentMapOf("head" to queueNodes.first().id.toString(), "tail" to queueNodes.last().id.toString())
        } else {
            persistentMapOf()
        }
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(
                nodes = queueNodes.toImmutableList(),
                pointers = finalPointers,
                lockedNodeIds = queueNodes.map { it.id.toString() }.toImmutableSet()
            ),
            activeLineIndex = 6,
            variableWatches = listOf(
                VariableWatch("status", "FIFO Verified", SemanticTone.RESOLVED_MINT),
                VariableWatch("remaining", queueNodes.size.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "QUEUE · COMPLETE",
                headline = "FIFO invariant confirmed: oldest values exited first",
                causalReason = "All enqueue (tail) and dequeue (head) operations executed in O(1) pointer time."
            )
        )
        return accumulator.build()
    }

    /**
     * Backward-compatible combined LIFO + FIFO sequence invoked by 1-arg [generateFrames].
     */
    @OptIn(ExperimentalUuidApi::class)
    private fun generateCombinedFrames(initialState: VisualStructureState.LinkedNodeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val inputValues = if (initialState.nodes.isNotEmpty()) {
            initialState.nodes.map { it.value }
        } else {
            listOf(10, 20, 30, 40)
        }

        val stackNodes = mutableListOf<LinkedNode>()
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(nodes = persistentListOf()),
            activeLineIndex = 1,
            variableWatches = listOf(VariableWatch("structure", "Stack (LIFO)", SemanticTone.FOCUS_VIOLET)),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "STACK (LIFO) · INIT",
                headline = "Initialize Stack (Last-In-First-Out)",
                causalReason = "Pushing and popping both occur at the top pointer in O(1)."
            )
        )

        for (i in 0 until minOf(inputValues.size, 4)) {
            val value = inputValues[i]
            val newNodeId = Uuid.random()
            val oldTopId = stackNodes.firstOrNull()?.id
            val newNode = LinkedNode(id = newNodeId, value = value, nextId = oldTopId, prevId = null)
            if (stackNodes.isNotEmpty()) stackNodes[0] = stackNodes[0].copy(prevId = newNodeId)
            stackNodes.add(0, newNode)
            accumulator.incMutations()

            val topIdStr = newNodeId.toString()
            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = stackNodes.toImmutableList(),
                    pointers = persistentMapOf("top" to topIdStr),
                    activeLinkIds = if (oldTopId != null) persistentSetOf("$topIdStr->$oldTopId") else persistentSetOf()
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("op", "push($value)", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("top", "Node($value)", SemanticTone.RESOLVED_MINT)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.MovePointer("top", stackNodes.size - 1),
                narrative = StepNarrative(
                    category = StepActionCategory.ENQUEUE_PUSH,
                    phaseTitle = "STACK · PUSH($value)",
                    headline = "Push $value onto top of Stack",
                    causalReason = "New node becomes top immediately in O(1).",
                    challengePrompt = "Advance top to the newly pushed node $value.",
                    challengeWrongHint = "Stack push places the new element at top."
                )
            )
        }

        val topNode = stackNodes.first()
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(
                nodes = stackNodes.toImmutableList(),
                pointers = persistentMapOf("top" to topNode.id.toString()),
                lockedNodeIds = persistentSetOf(topNode.id.toString())
            ),
            activeLineIndex = 3,
            variableWatches = listOf(VariableWatch("peek", "Node(${topNode.value})", SemanticTone.RESOLVED_MINT)),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.COMPARE,
                phaseTitle = "STACK · PEEK()",
                headline = "Peek top = ${topNode.value} without removing it",
                causalReason = "Peek inspects the most recently pushed value in O(1)."
            )
        )

        accumulator.incMutations()
        val poppedNode = stackNodes.removeAt(0)
        val newTopNode = stackNodes.firstOrNull()
        if (newTopNode != null) stackNodes[0] = newTopNode.copy(prevId = null)
        val popPointers = if (newTopNode != null) persistentMapOf("top" to newTopNode.id.toString()) else persistentMapOf()

        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(
                nodes = stackNodes.toImmutableList(),
                pointers = popPointers,
                mutatingLinkIds = persistentSetOf("${poppedNode.id}->${newTopNode?.id ?: "null"}")
            ),
            activeLineIndex = 4,
            variables = mapOf("invariant" to "Popped element is most recently pushed (LIFO)"),
            variableWatches = listOf(
                VariableWatch("op", "pop() -> ${poppedNode.value}", SemanticTone.MUTATION_CORAL),
                VariableWatch("invariant", "Popped element is most recently pushed (LIFO)", SemanticTone.RESOLVED_MINT)
            ),
            hapticCue = HapticCue.SWAP_THUD,
            expectedUserAction = ExpectedAction.RewirePointer(poppedNode.id.toString(), newTopNode?.id?.toString()),
            narrative = StepNarrative(
                category = StepActionCategory.DEQUEUE_POP,
                phaseTitle = "STACK · POP() -> ${poppedNode.value}",
                headline = "Popped ${poppedNode.value} (LIFO: newest removed first)",
                causalReason = "Pop detaches top in O(1), exposing ${newTopNode?.value ?: "null"}.",
                challengePrompt = "Detach popped top ${poppedNode.value} and point top to ${newTopNode?.value ?: "null"}.",
                challengeWrongHint = "LIFO pops strictly from the top pointer."
            )
        )

        val queueNodes = mutableListOf<LinkedNode>()
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(nodes = persistentListOf()),
            activeLineIndex = 5,
            variableWatches = listOf(VariableWatch("structure", "Queue (FIFO)", SemanticTone.FOCUS_VIOLET)),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "QUEUE (FIFO) · INIT",
                headline = "Initialize Queue (First-In-First-Out)",
                causalReason = "Enqueue appends at tail and dequeue removes from head in O(1)."
            )
        )

        for (i in 0 until minOf(inputValues.size, 4)) {
            val value = inputValues[i]
            val newNodeId = Uuid.random()
            val oldTail = queueNodes.lastOrNull()
            val newNode = LinkedNode(id = newNodeId, value = value, nextId = null, prevId = oldTail?.id)
            if (oldTail != null) queueNodes[queueNodes.lastIndex] = oldTail.copy(nextId = newNodeId)
            queueNodes.add(newNode)
            accumulator.incMutations()

            val headIdStr = queueNodes.first().id.toString()
            val tailIdStr = newNodeId.toString()
            accumulator.emitFrame(
                structureState = VisualStructureState.LinkedNodeState(
                    nodes = queueNodes.toImmutableList(),
                    pointers = persistentMapOf("head" to headIdStr, "tail" to tailIdStr),
                    activeLinkIds = if (oldTail != null) persistentSetOf("${oldTail.id}->$tailIdStr") else persistentSetOf()
                ),
                activeLineIndex = 6,
                variableWatches = listOf(
                    VariableWatch("op", "enqueue($value)", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("tail", "Node($value)", SemanticTone.FOCUS_VIOLET)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.MovePointer("tail", queueNodes.size - 1),
                narrative = StepNarrative(
                    category = StepActionCategory.ENQUEUE_PUSH,
                    phaseTitle = "QUEUE · ENQUEUE($value)",
                    headline = "Enqueue $value at tail",
                    causalReason = "Appending at tail preserves FIFO arrival order in O(1).",
                    challengePrompt = "Advance tail to the newly enqueued node $value.",
                    challengeWrongHint = "Queue enqueue always appends at tail."
                )
            )
        }

        val frontNode = queueNodes.first()
        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(
                nodes = queueNodes.toImmutableList(),
                pointers = persistentMapOf("head" to frontNode.id.toString(), "tail" to queueNodes.last().id.toString()),
                lockedNodeIds = persistentSetOf(frontNode.id.toString())
            ),
            activeLineIndex = 7,
            variableWatches = listOf(VariableWatch("front", "Node(${frontNode.value})", SemanticTone.RESOLVED_MINT)),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.COMPARE,
                phaseTitle = "QUEUE · FRONT()",
                headline = "Front of queue is ${frontNode.value}",
                causalReason = "${frontNode.value} was enqueued earliest and is next to dequeue."
            )
        )

        accumulator.incMutations()
        val dequeuedNode = queueNodes.removeAt(0)
        val newHeadNode = queueNodes.firstOrNull()
        if (newHeadNode != null) queueNodes[0] = newHeadNode.copy(prevId = null)
        val deqPointers = if (newHeadNode != null) {
            persistentMapOf("head" to newHeadNode.id.toString(), "tail" to queueNodes.last().id.toString())
        } else {
            persistentMapOf()
        }

        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(
                nodes = queueNodes.toImmutableList(),
                pointers = deqPointers,
                mutatingLinkIds = persistentSetOf("${dequeuedNode.id}->${newHeadNode?.id ?: "null"}")
            ),
            activeLineIndex = 8,
            variables = mapOf("invariant" to "Dequeued element is earliest enqueued (FIFO)"),
            variableWatches = listOf(
                VariableWatch("op", "dequeue() -> ${dequeuedNode.value}", SemanticTone.MUTATION_CORAL),
                VariableWatch("invariant", "Dequeued element is earliest enqueued (FIFO)", SemanticTone.RESOLVED_MINT)
            ),
            hapticCue = HapticCue.SWAP_THUD,
            expectedUserAction = ExpectedAction.RewirePointer(dequeuedNode.id.toString(), newHeadNode?.id?.toString()),
            narrative = StepNarrative(
                category = StepActionCategory.DEQUEUE_POP,
                phaseTitle = "QUEUE · DEQUEUE() -> ${dequeuedNode.value}",
                headline = "Dequeued ${dequeuedNode.value} (FIFO: oldest removed first)",
                causalReason = "Dequeue detaches head in O(1), advancing head to ${newHeadNode?.value ?: "null"}.",
                challengePrompt = "Detach front node ${dequeuedNode.value} and advance head to ${newHeadNode?.value ?: "null"}.",
                challengeWrongHint = "FIFO dequeues strictly from head."
            )
        )

        accumulator.emitFrame(
            structureState = VisualStructureState.LinkedNodeState(
                nodes = queueNodes.toImmutableList(),
                pointers = deqPointers,
                lockedNodeIds = queueNodes.map { it.id.toString() }.toImmutableSet()
            ),
            activeLineIndex = 9,
            variableWatches = listOf(
                VariableWatch("status", "LIFO & FIFO Verified", SemanticTone.RESOLVED_MINT),
                VariableWatch("mutations", accumulator.currentMutations.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · LIFO vs FIFO",
                headline = "LIFO (Stack) and FIFO (Queue) invariants verified",
                causalReason = "Identical insertion order yields opposite removal order: newest-first vs oldest-first."
            )
        )

        return accumulator.build()
    }
}
