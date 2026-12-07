package com.unravel.core.engine.generator

import com.unravel.core.engine.layout.TreeLayoutEngine
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.CalloutAnchor
import com.unravel.core.engine.model.CanvasCallout
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.HapticCue
import com.unravel.core.engine.model.RotationDirection
import com.unravel.core.engine.model.SemanticTone
import com.unravel.core.engine.model.StepActionCategory
import com.unravel.core.engine.model.StepNarrative
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VariableWatch
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlin.math.max
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Cluster 4: AVL Tree Rotations Sequence Generator.
 * Supports selectable sub-variants (`avl_full`, `avl_ll_right`, `avl_rr_left`, `avl_lr_double`, `avl_rl_double`)
 * with `showBalanceMetrics = true`, BF = height(L) - height(R) explanations, and 1..7 line sync.
 */
@OptIn(ExperimentalUuidApi::class)
class AvlRotationsGenerator : AlgorithmGenerator<VisualStructureState.HierarchyTreeState> {

    override val algorithmId: AlgorithmId = AlgorithmId.AVL_ROTATIONS

    private class AvlMutableNode(
        val id: Uuid,
        val value: Int,
        var left: AvlMutableNode? = null,
        var right: AvlMutableNode? = null,
        var height: Int = 1
    ) {
        val balanceFactor: Int
            get() = (left?.height ?: 0) - (right?.height ?: 0)

        fun updateHeight() {
            height = 1 + max(left?.height ?: 0, right?.height ?: 0)
        }

        fun collectAll(list: MutableList<TreeNode>) {
            list.add(
                TreeNode(
                    id = id,
                    value = value,
                    leftId = left?.id,
                    rightId = right?.id,
                    height = height,
                    balanceFactor = balanceFactor
                )
            )
            left?.collectAll(list)
            right?.collectAll(list)
        }
    }

    override fun generateFrames(initialState: VisualStructureState.HierarchyTreeState): ImmutableList<AlgorithmFrame> =
        generateFrames(initialState, "avl_full")

    override fun generateFrames(
        initialState: VisualStructureState.HierarchyTreeState,
        variantId: String
    ): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)

        val valuesToInsert = when (variantId) {
            "avl_ll_right" -> listOf(30, 20, 10)
            "avl_rr_left" -> listOf(10, 20, 30)
            "avl_lr_double" -> listOf(30, 10, 20)
            "avl_rl_double" -> listOf(10, 30, 20)
            else -> if (initialState.nodes.isNotEmpty()) {
                initialState.nodes.map { it.value }
            } else {
                listOf(10, 20, 30, 40, 50, 25)
            }
        }

        var root: AvlMutableNode? = null

        fun getLayout(): TreeLayoutEngine.LayoutResult {
            val list = mutableListOf<TreeNode>()
            root?.collectAll(list)
            return TreeLayoutEngine.layout(list, root?.id)
        }

        // Line 1: Setup
        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = persistentListOf(),
                showBalanceMetrics = true
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("variant", variantId, SemanticTone.FOCUS_VIOLET),
                VariableWatch("invariant", "|BF| <= 1", SemanticTone.RESOLVED_MINT)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "AVL SETUP · BF = h(L) - h(R)",
                headline = "Insert ${valuesToInsert.size} nodes while enforcing |BF| <= 1",
                causalReason = "Whenever Balance Factor hits +2 (left-heavy) or -2 (right-heavy), AVL rotates the spine to restore O(log n) height."
            )
        )

        fun rotateRight(pivot: AvlMutableNode, caseLabel: String, causalNote: String, lineIdx: Int): AvlMutableNode {
            val pivotIdStr = pivot.id.toString()
            val newRoot = pivot.left!!
            val oldBf = pivot.balanceFactor

            // Micro-frame 1: Highlight unbalanced pivot
            val layout1 = getLayout()
            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = layout1.nodes,
                    edges = layout1.edges,
                    activeNodeId = pivotIdStr,
                    rotatingSubtreeRootId = pivotIdStr,
                    showBalanceMetrics = true
                ),
                activeLineIndex = lineIdx,
                variableWatches = listOf(
                    VariableWatch("case", caseLabel, SemanticTone.MUTATION_CORAL),
                    VariableWatch("pivot", "${pivot.value} (BF=$oldBf)", SemanticTone.MUTATION_CORAL),
                    VariableWatch("rotate", "RIGHT", SemanticTone.FOCUS_VIOLET)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.RotateSubtree(pivotIdStr, RotationDirection.RIGHT),
                narrative = StepNarrative(
                    category = StepActionCategory.ROTATE,
                    phaseTitle = "AVL $caseLabel · ROTATE RIGHT",
                    headline = "Imbalance at ${pivot.value} (BF = $oldBf) -> Rotate Right",
                    causalReason = causalNote,
                    challengePrompt = "Node ${pivot.value} has BF = $oldBf ($caseLabel). Which rotation restores balance?",
                    challengeWrongHint = "Left-heavy pivot ${pivot.value} requires a Right Rotation so ${newRoot.value} rises as new parent.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("BF=$oldBf · ROT R", CalloutAnchor.NodeId(pivotIdStr), SemanticTone.MUTATION_CORAL)
                    )
                )
            )

            // Micro-frame 2: Execute pointer rewire
            accumulator.incSwaps()
            accumulator.incMutations()
            pivot.left = newRoot.right
            newRoot.right = pivot
            pivot.updateHeight()
            newRoot.updateHeight()

            val layout2 = getLayout()
            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = layout2.nodes,
                    edges = layout2.edges,
                    activeNodeId = newRoot.id.toString(),
                    rotatingSubtreeRootId = newRoot.id.toString(),
                    showBalanceMetrics = true
                ),
                activeLineIndex = lineIdx,
                variableWatches = listOf(
                    VariableWatch("newRoot", "${newRoot.value} (BF=${newRoot.balanceFactor})", SemanticTone.RESOLVED_MINT),
                    VariableWatch("rightChild", "${pivot.value} (BF=${pivot.balanceFactor})", SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.SWAP_THUD,
                narrative = StepNarrative(
                    category = StepActionCategory.ROTATE,
                    phaseTitle = "AVL ROTATE RIGHT · COMPLETE",
                    headline = "${newRoot.value} rose to subtree root; ${pivot.value} dropped right",
                    causalReason = "BST order is preserved while subtree height shrinks and |BF| returns to <= 1."
                )
            )

            return newRoot
        }

        fun rotateLeft(pivot: AvlMutableNode, caseLabel: String, causalNote: String, lineIdx: Int): AvlMutableNode {
            val pivotIdStr = pivot.id.toString()
            val newRoot = pivot.right!!
            val oldBf = pivot.balanceFactor

            // Micro-frame 1: Highlight unbalanced pivot
            val layout1 = getLayout()
            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = layout1.nodes,
                    edges = layout1.edges,
                    activeNodeId = pivotIdStr,
                    rotatingSubtreeRootId = pivotIdStr,
                    showBalanceMetrics = true
                ),
                activeLineIndex = lineIdx,
                variableWatches = listOf(
                    VariableWatch("case", caseLabel, SemanticTone.MUTATION_CORAL),
                    VariableWatch("pivot", "${pivot.value} (BF=$oldBf)", SemanticTone.MUTATION_CORAL),
                    VariableWatch("rotate", "LEFT", SemanticTone.FOCUS_VIOLET)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.RotateSubtree(pivotIdStr, RotationDirection.LEFT),
                narrative = StepNarrative(
                    category = StepActionCategory.ROTATE,
                    phaseTitle = "AVL $caseLabel · ROTATE LEFT",
                    headline = "Imbalance at ${pivot.value} (BF = $oldBf) -> Rotate Left",
                    causalReason = causalNote,
                    challengePrompt = "Node ${pivot.value} has BF = $oldBf ($caseLabel). Which rotation restores balance?",
                    challengeWrongHint = "Right-heavy pivot ${pivot.value} requires a Left Rotation so ${newRoot.value} rises as new parent.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("BF=$oldBf · ROT L", CalloutAnchor.NodeId(pivotIdStr), SemanticTone.MUTATION_CORAL)
                    )
                )
            )

            // Micro-frame 2: Execute pointer rewire
            accumulator.incSwaps()
            accumulator.incMutations()
            pivot.right = newRoot.left
            newRoot.left = pivot
            pivot.updateHeight()
            newRoot.updateHeight()

            val layout2 = getLayout()
            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = layout2.nodes,
                    edges = layout2.edges,
                    activeNodeId = newRoot.id.toString(),
                    rotatingSubtreeRootId = newRoot.id.toString(),
                    showBalanceMetrics = true
                ),
                activeLineIndex = lineIdx,
                variableWatches = listOf(
                    VariableWatch("newRoot", "${newRoot.value} (BF=${newRoot.balanceFactor})", SemanticTone.RESOLVED_MINT),
                    VariableWatch("leftChild", "${pivot.value} (BF=${pivot.balanceFactor})", SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.SWAP_THUD,
                narrative = StepNarrative(
                    category = StepActionCategory.ROTATE,
                    phaseTitle = "AVL ROTATE LEFT · COMPLETE",
                    headline = "${newRoot.value} rose to subtree root; ${pivot.value} dropped left",
                    causalReason = "BST order is preserved while subtree height shrinks and |BF| returns to <= 1."
                )
            )

            return newRoot
        }

        fun insertNode(current: AvlMutableNode?, value: Int): AvlMutableNode {
            if (current == null) {
                accumulator.incMutations()
                return AvlMutableNode(id = Uuid.random(), value = value)
            }

            accumulator.incComparisons()
            if (value < current.value) {
                current.left = insertNode(current.left, value)
            } else if (value > current.value) {
                current.right = insertNode(current.right, value)
            } else {
                return current
            }

            current.updateHeight()
            val bf = current.balanceFactor

            if (bf > 1 && current.left != null) {
                return if (current.left!!.balanceFactor >= 0) {
                    rotateRight(
                        pivot = current,
                        caseLabel = "LL",
                        causalNote = "Straight Left-Left spine (BF=+2, child BF>=0): a single Right Rotation pulls middle node up.",
                        lineIdx = 4
                    )
                } else {
                    current.left = rotateLeft(
                        pivot = current.left!!,
                        caseLabel = "LR (Step 1/2)",
                        causalNote = "Left-Right zig-zag bends inward: first rotate left child Left to straighten into an LL spine.",
                        lineIdx = 6
                    )
                    rotateRight(
                        pivot = current,
                        caseLabel = "LR (Step 2/2)",
                        causalNote = "Zig-zag straightened into LL spine: now rotate parent Right so middle value becomes root.",
                        lineIdx = 6
                    )
                }
            }

            if (bf < -1 && current.right != null) {
                return if (current.right!!.balanceFactor <= 0) {
                    rotateLeft(
                        pivot = current,
                        caseLabel = "RR",
                        causalNote = "Straight Right-Right spine (BF=-2, child BF<=0): a single Left Rotation pulls middle node up.",
                        lineIdx = 5
                    )
                } else {
                    current.right = rotateRight(
                        pivot = current.right!!,
                        caseLabel = "RL (Step 1/2)",
                        causalNote = "Right-Left zig-zag bends inward: first rotate right child Right to straighten into an RR spine.",
                        lineIdx = 6
                    )
                    rotateLeft(
                        pivot = current,
                        caseLabel = "RL (Step 2/2)",
                        causalNote = "Zig-zag straightened into RR spine: now rotate parent Left so middle value becomes root.",
                        lineIdx = 6
                    )
                }
            }

            return current
        }

        for (value in valuesToInsert) {
            if (accumulator.frameCount >= AlgorithmGenerator.MAX_FRAMES - 10) break
            root = insertNode(root, value)
            val stepLayout = getLayout()

            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = stepLayout.nodes,
                    edges = stepLayout.edges,
                    activeNodeId = root.id.toString(),
                    showBalanceMetrics = true
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("inserted", value.toString(), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("root", "${root.value} (h=${root.height}, BF=${root.balanceFactor})", SemanticTone.RESOLVED_MINT)
                ),
                hapticCue = HapticCue.TICK,
                narrative = StepNarrative(
                    category = StepActionCategory.INVARIANT_LOCKED,
                    phaseTitle = "AVL INSERT($value) · BALANCED",
                    headline = "Inserted $value; root is ${root.value} (h=${root.height}, BF=${root.balanceFactor})",
                    causalReason = "Heights updated bottom-up; |BF| <= 1 holds at every node."
                )
            )
        }

        // Line 7: Final completion frame
        val finalLayout = getLayout()
        val allNodeIds = finalLayout.nodes.map { it.id.toString() }

        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = finalLayout.nodes,
                edges = finalLayout.edges,
                traversalOrderIds = allNodeIds.toImmutableList(),
                visitedNodeIds = allNodeIds.toImmutableSet(),
                showBalanceMetrics = true
            ),
            activeLineIndex = 7,
            variableWatches = listOf(
                VariableWatch("status", "|BF| <= 1 Verified", SemanticTone.RESOLVED_MINT),
                VariableWatch("height", (root?.height ?: 0).toString(), SemanticTone.NEUTRAL),
                VariableWatch("rotations", accumulator.currentSwaps.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · AVL BALANCED",
                headline = "All ${finalLayout.nodes.size} nodes balanced (height=${root?.height ?: 0}, ${accumulator.currentSwaps} rotations)",
                causalReason = "Self-balancing rotations guarantee O(log n) search, insert, and delete even on sorted inputs."
            )
        )

        return accumulator.build()
    }
}
