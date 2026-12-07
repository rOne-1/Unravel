package com.unravel.core.engine.generator

import com.unravel.core.engine.layout.TreeLayoutEngine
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
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VariableWatch
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Cluster 4: Binary Search Tree Operations Sequence Generator.
 * Supports focused sub-variants (`bst_insert`, `bst_search`, `bst_delete`, `bst_inorder`)
 * with `showBalanceMetrics = false`, 2-child Predecessor vs Successor `candidateNodeIds`,
 * and zero raw UUIDs in variable watches.
 */
@OptIn(ExperimentalUuidApi::class)
class BstOperationsGenerator : AlgorithmGenerator<VisualStructureState.HierarchyTreeState> {

    override val algorithmId: AlgorithmId = AlgorithmId.BST_OPERATIONS

    private data class MutableNode(
        val id: Uuid,
        var value: Int,
        var leftId: Uuid? = null,
        var rightId: Uuid? = null
    ) {
        fun toTreeNode(): TreeNode = TreeNode(
            id = id,
            value = value,
            leftId = leftId,
            rightId = rightId
        )
    }

    override fun generateFrames(initialState: VisualStructureState.HierarchyTreeState): ImmutableList<AlgorithmFrame> =
        generateFullTour(initialState)

    override fun generateFrames(
        initialState: VisualStructureState.HierarchyTreeState,
        variantId: String
    ): ImmutableList<AlgorithmFrame> {
        return when (variantId) {
            "bst_insert" -> generateInsertVariant(initialState)
            "bst_search" -> generateSearchVariant(initialState)
            "bst_delete" -> generateDeleteVariant(initialState)
            "bst_inorder" -> generateInOrderVariant(initialState)
            else -> generateInsertVariant(initialState)
        }
    }

    private fun extractValues(initialState: VisualStructureState.HierarchyTreeState): List<Int> =
        if (initialState.nodes.isNotEmpty()) {
            initialState.nodes.map { it.value }
        } else {
            listOf(50, 30, 70, 20, 40, 60, 80)
        }

    private fun buildQuietTree(values: List<Int>): Pair<MutableMap<Uuid, MutableNode>, Uuid?> {
        val treeNodes = mutableMapOf<Uuid, MutableNode>()
        var rootId: Uuid? = null
        for (value in values) {
            val newId = Uuid.random()
            val newNode = MutableNode(newId, value)
            if (rootId == null) {
                rootId = newId
                treeNodes[newId] = newNode
            } else {
                var currId: Uuid = rootId
                while (true) {
                    val curr = treeNodes.getValue(currId)
                    if (value < curr.value) {
                        if (curr.leftId == null) {
                            curr.leftId = newId
                            treeNodes[newId] = newNode
                            break
                        }
                        currId = curr.leftId!!
                    } else if (value > curr.value) {
                        if (curr.rightId == null) {
                            curr.rightId = newId
                            treeNodes[newId] = newNode
                            break
                        }
                        currId = curr.rightId!!
                    } else {
                        break
                    }
                }
            }
        }
        return treeNodes to rootId
    }

    private fun layoutOf(treeNodes: Map<Uuid, MutableNode>, rootId: Uuid?): TreeLayoutEngine.LayoutResult =
        TreeLayoutEngine.layout(treeNodes.values.map { it.toTreeNode() }, rootId)

    private fun emitInsertSequence(
        accumulator: FrameAccumulator,
        values: List<Int>,
        treeNodes: MutableMap<Uuid, MutableNode>,
        initialRootId: Uuid?
    ): Uuid? {
        var rootId = initialRootId
        for (value in values) {
            if (accumulator.frameCount >= AlgorithmGenerator.MAX_FRAMES - 6) break
            val newNodeId = Uuid.random()
            val newNode = MutableNode(id = newNodeId, value = value)

            if (rootId == null) {
                rootId = newNodeId
                treeNodes[newNodeId] = newNode
                val layoutRes = layoutOf(treeNodes, rootId)
                accumulator.incMutations()
                accumulator.emitFrame(
                    structureState = VisualStructureState.HierarchyTreeState(
                        nodes = layoutRes.nodes,
                        edges = layoutRes.edges,
                        activeNodeId = newNodeId.toString(),
                        showBalanceMetrics = false
                    ),
                    activeLineIndex = 2,
                    variableWatches = listOf(
                        VariableWatch("op", "insert($value)", SemanticTone.FOCUS_VIOLET),
                        VariableWatch("root", value.toString(), SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.TICK,
                    narrative = StepNarrative(
                        category = StepActionCategory.WRITE,
                        phaseTitle = "BST INSERT($value) · ROOT",
                        headline = "Insert $value as the root of the empty BST",
                        causalReason = "With root == null, the first inserted value becomes the tree's root signpost.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("ROOT $value", CalloutAnchor.NodeId(newNodeId.toString()), SemanticTone.RESOLVED_MINT)
                        )
                    )
                )
            } else {
                var currId: Uuid = rootId
                val visited = mutableSetOf<String>()
                var isDuplicate = false

                while (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 6) {
                    accumulator.incComparisons()
                    val currNode = treeNodes.getValue(currId)
                    visited.add(currId.toString())
                    val layoutRes = layoutOf(treeNodes, rootId)

                    if (value == currNode.value) {
                        isDuplicate = true
                        accumulator.emitFrame(
                            structureState = VisualStructureState.HierarchyTreeState(
                                nodes = layoutRes.nodes,
                                edges = layoutRes.edges,
                                activeNodeId = currId.toString(),
                                visitedNodeIds = visited.toImmutableSet(),
                                showBalanceMetrics = false
                            ),
                            activeLineIndex = 5,
                            variableWatches = listOf(
                                VariableWatch("op", "insert($value)", SemanticTone.NEUTRAL),
                                VariableWatch("node", currNode.value.toString(), SemanticTone.NEUTRAL)
                            ),
                            hapticCue = HapticCue.TICK,
                            narrative = StepNarrative(
                                category = StepActionCategory.COMPARE,
                                phaseTitle = "BST INSERT($value) · DUPLICATE",
                                headline = "$value == ${currNode.value} -> Duplicate ignored",
                                causalReason = "Strict-set BST ignores duplicate keys so Left < Node < Right stays unambiguous."
                            )
                        )
                        break
                    }

                    val goLeft = value < currNode.value
                    val targetNextId = if (goLeft) currNode.leftId else currNode.rightId
                    val dirLabel = if (goLeft) "LEFT" else "RIGHT"
                    val opSymbol = if (goLeft) "<" else ">"

                    accumulator.emitFrame(
                        structureState = VisualStructureState.HierarchyTreeState(
                            nodes = layoutRes.nodes,
                            edges = layoutRes.edges,
                            activeNodeId = currId.toString(),
                            visitedNodeIds = visited.toImmutableSet(),
                            showBalanceMetrics = false
                        ),
                        activeLineIndex = if (goLeft) 3 else 4,
                        variableWatches = listOf(
                            VariableWatch("op", "insert($value)", SemanticTone.FOCUS_VIOLET),
                            VariableWatch("node", currNode.value.toString(), SemanticTone.FOCUS_VIOLET),
                            VariableWatch("branch", dirLabel, SemanticTone.MUTATION_CORAL)
                        ),
                        hapticCue = HapticCue.TICK,
                        expectedUserAction = targetNextId?.let { ExpectedAction.SelectBranch(it.toString()) }
                            ?: ExpectedAction.KeepAndAdvance,
                        narrative = StepNarrative(
                            category = StepActionCategory.BRANCH,
                            phaseTitle = "BST INSERT($value) · AT ${currNode.value}",
                            headline = "$value $opSymbol ${currNode.value} -> Branch $dirLabel",
                            causalReason = "BST rule requires values ${if (goLeft) "smaller" else "larger"} than ${currNode.value} in its ${dirLabel.lowercase()} subtree.",
                            challengePrompt = "Inserting $value at node ${currNode.value}. Which branch preserves Left < Node < Right?",
                            challengeWrongHint = "$value $opSymbol ${currNode.value}, so $value must go $dirLabel of ${currNode.value}.",
                            canvasCallouts = persistentListOf(
                                CanvasCallout("$value $opSymbol ${currNode.value}", CalloutAnchor.NodeId(currId.toString()), SemanticTone.FOCUS_VIOLET)
                            )
                        )
                    )

                    if (goLeft) {
                        if (currNode.leftId == null) {
                            currNode.leftId = newNodeId
                            treeNodes[newNodeId] = newNode
                            break
                        }
                        currId = currNode.leftId!!
                    } else {
                        if (currNode.rightId == null) {
                            currNode.rightId = newNodeId
                            treeNodes[newNodeId] = newNode
                            break
                        }
                        currId = currNode.rightId!!
                    }
                }

                if (!isDuplicate) {
                    accumulator.incMutations()
                    val updatedLayout = layoutOf(treeNodes, rootId)
                    accumulator.emitFrame(
                        structureState = VisualStructureState.HierarchyTreeState(
                            nodes = updatedLayout.nodes,
                            edges = updatedLayout.edges,
                            activeNodeId = newNodeId.toString(),
                            visitedNodeIds = visited.toImmutableSet(),
                            showBalanceMetrics = false
                        ),
                        activeLineIndex = 6,
                        variableWatches = listOf(
                            VariableWatch("inserted", value.toString(), SemanticTone.RESOLVED_MINT),
                            VariableWatch("totalNodes", treeNodes.size.toString(), SemanticTone.NEUTRAL)
                        ),
                        hapticCue = HapticCue.TICK,
                        narrative = StepNarrative(
                            category = StepActionCategory.INVARIANT_LOCKED,
                            phaseTitle = "BST INSERT($value) · ATTACHED",
                            headline = "Attached leaf node $value (total = ${treeNodes.size})",
                            causalReason = "Open child slot reached; global Left < Node < Right invariant holds across the tree.",
                            canvasCallouts = persistentListOf(
                                CanvasCallout("+$value", CalloutAnchor.NodeId(newNodeId.toString()), SemanticTone.RESOLVED_MINT)
                            )
                        )
                    )
                }
            }
        }
        return rootId
    }

    private fun generateInsertVariant(initialState: VisualStructureState.HierarchyTreeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val values = extractValues(initialState)
        val treeNodes = mutableMapOf<Uuid, MutableNode>()

        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = persistentListOf(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 1,
            variableWatches = listOf(VariableWatch("op", "BST Insert", SemanticTone.FOCUS_VIOLET)),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "BST · INSERT SEQUENCE",
                headline = "Build BST by inserting ${values.size} values",
                causalReason = "Every insertion descends from root using Left < Node < Right until an open child slot is found."
            )
        )

        val rootId = emitInsertSequence(accumulator, values, treeNodes, null)
        val finalLayout = layoutOf(treeNodes, rootId)
        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = finalLayout.nodes,
                edges = finalLayout.edges,
                visitedNodeIds = finalLayout.nodes.map { it.id.toString() }.toImmutableSet(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 6,
            variableWatches = listOf(
                VariableWatch("status", "BST Built", SemanticTone.RESOLVED_MINT),
                VariableWatch("nodes", treeNodes.size.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "BST INSERT · COMPLETE",
                headline = "Built ${treeNodes.size}-node BST satisfying Left < Node < Right",
                causalReason = "Every node in every left subtree is strictly smaller than its ancestor, and every right node is larger."
            )
        )
        return accumulator.build()
    }

    private fun generateSearchVariant(initialState: VisualStructureState.HierarchyTreeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val values = extractValues(initialState)
        val (treeNodes, rootId) = buildQuietTree(values)
        val target = values.getOrNull(values.size / 2) ?: values.first()

        val initialLayout = layoutOf(treeNodes, rootId)
        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = initialLayout.nodes,
                edges = initialLayout.edges,
                activeNodeId = rootId?.toString(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("op", "search($target)", SemanticTone.FOCUS_VIOLET),
                VariableWatch("target", target.toString(), SemanticTone.RESOLVED_MINT)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "BST SEARCH($target) · START",
                headline = "Start searching at root for target $target",
                causalReason = "Each comparison eliminates an entire half-subtree in O(h) time."
            )
        )

        emitSearchPhase(accumulator, treeNodes, rootId, target, lineStart = 2)
        return accumulator.build()
    }

    private fun emitSearchPhase(
        accumulator: FrameAccumulator,
        treeNodes: Map<Uuid, MutableNode>,
        rootId: Uuid?,
        searchTarget: Int,
        lineStart: Int
    ) {
        if (rootId == null) return
        var currId: Uuid? = rootId
        val searchVisited = mutableSetOf<String>()

        while (currId != null && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 4) {
            accumulator.incComparisons()
            val curr = treeNodes.getValue(currId)
            searchVisited.add(currId.toString())
            val layoutRes = layoutOf(treeNodes, rootId)

            if (curr.value == searchTarget) {
                accumulator.emitFrame(
                    structureState = VisualStructureState.HierarchyTreeState(
                        nodes = layoutRes.nodes,
                        edges = layoutRes.edges,
                        activeNodeId = currId.toString(),
                        visitedNodeIds = searchVisited.toImmutableSet(),
                        showBalanceMetrics = false
                    ),
                    activeLineIndex = 3,
                    variables = mapOf(
                        "operation" to "search($searchTarget)",
                        "result" to "Found $searchTarget!",
                        "nodeValue" to curr.value.toString()
                    ),
                    variableWatches = listOf(
                        VariableWatch("op", "search($searchTarget)", SemanticTone.RESOLVED_MINT),
                        VariableWatch("result", "Found $searchTarget!", SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.SUCCESS_LOCK,
                    narrative = StepNarrative(
                        category = StepActionCategory.INVARIANT_LOCKED,
                        phaseTitle = "BST SEARCH · FOUND",
                        headline = "Found $searchTarget at node ${curr.value}!",
                        causalReason = "Target matched after visiting only ${searchVisited.size} nodes along a single root-to-node path.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("FOUND $searchTarget", CalloutAnchor.NodeId(currId.toString()), SemanticTone.RESOLVED_MINT)
                        )
                    )
                )
                return
            }

            val goLeft = searchTarget < curr.value
            val nextId = if (goLeft) curr.leftId else curr.rightId
            val dir = if (goLeft) "LEFT" else "RIGHT"
            val opSym = if (goLeft) "<" else ">"

            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = layoutRes.nodes,
                    edges = layoutRes.edges,
                    activeNodeId = currId.toString(),
                    visitedNodeIds = searchVisited.toImmutableSet(),
                    showBalanceMetrics = false
                ),
                activeLineIndex = if (goLeft) 4 else 5,
                variableWatches = listOf(
                    VariableWatch("op", "search($searchTarget)", SemanticTone.FOCUS_VIOLET),
                    VariableWatch("current", curr.value.toString(), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("branch", dir, SemanticTone.MUTATION_CORAL)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = nextId?.let { ExpectedAction.SelectBranch(it.toString()) },
                narrative = StepNarrative(
                    category = StepActionCategory.BRANCH,
                    phaseTitle = "BST SEARCH($searchTarget) · AT ${curr.value}",
                    headline = "$searchTarget $opSym ${curr.value} -> Go $dir",
                    causalReason = "Because $searchTarget $opSym ${curr.value}, the entire ${if (goLeft) "right" else "left"} subtree is eliminated.",
                    challengePrompt = nextId?.let { "Searching for $searchTarget at node ${curr.value}. Select the $dir child." },
                    challengeWrongHint = nextId?.let { "$searchTarget $opSym ${curr.value}, so branch $dir." },
                    canvasCallouts = persistentListOf(
                        CanvasCallout("$searchTarget $opSym ${curr.value}", CalloutAnchor.NodeId(currId.toString()), SemanticTone.FOCUS_VIOLET)
                    )
                )
            )
            currId = nextId
        }

        // Target missing (line 6)
        val layoutRes = layoutOf(treeNodes, rootId)
        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = layoutRes.nodes,
                edges = layoutRes.edges,
                visitedNodeIds = searchVisited.toImmutableSet(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 6,
            variableWatches = listOf(
                VariableWatch("op", "search($searchTarget)", SemanticTone.MUTATION_CORAL),
                VariableWatch("result", "Not Found", SemanticTone.MUTATION_CORAL)
            ),
            hapticCue = HapticCue.ERROR_BUZZ,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "BST SEARCH · MISSING",
                headline = "Reached null branch: $searchTarget is not in the BST",
                causalReason = "If $searchTarget existed, BST ordering guarantees it would have been along this path."
            )
        )
    }

    private fun generateDeleteVariant(initialState: VisualStructureState.HierarchyTreeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val values = extractValues(initialState)
        val (treeNodes, initialRootId) = buildQuietTree(values)
        var rootId = initialRootId

        val initialLayout = layoutOf(treeNodes, rootId)
        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = initialLayout.nodes,
                edges = initialLayout.edges,
                activeNodeId = rootId?.toString(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 1,
            variableWatches = listOf(VariableWatch("op", "BST Delete", SemanticTone.FOCUS_VIOLET)),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "BST DELETE · LOCATE TARGET",
                headline = "Locate deletion target in ${treeNodes.size}-node BST",
                causalReason = "Deletion handles 0-child leaves, 1-child splices, and 2-child Successor replacement."
            )
        )

        rootId = emitDeletePhase(accumulator, treeNodes, rootId)
        val finalLayout = layoutOf(treeNodes, rootId)
        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = finalLayout.nodes,
                edges = finalLayout.edges,
                visitedNodeIds = finalLayout.nodes.map { it.id.toString() }.toImmutableSet(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 6,
            variableWatches = listOf(
                VariableWatch("status", "BST Valid", SemanticTone.RESOLVED_MINT),
                VariableWatch("nodes", treeNodes.size.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "BST DELETE · COMPLETE",
                headline = "Deletion complete; ${treeNodes.size} nodes preserve Left < Node < Right",
                causalReason = "Replacing with the In-Order Successor kept every left descendant smaller and every right descendant larger."
            )
        )
        return accumulator.build()
    }

    private fun emitDeletePhase(
        accumulator: FrameAccumulator,
        treeNodes: MutableMap<Uuid, MutableNode>,
        initialRootId: Uuid?
    ): Uuid? {
        var rootId = initialRootId
        // Prefer a 2-child node (e.g., 30 or 50) to showcase equidistant Predecessor vs Successor tie-breaker
        val deleteTargetNode = treeNodes.values.firstOrNull { it.leftId != null && it.rightId != null }
            ?: treeNodes.values.firstOrNull { it.leftId != null || it.rightId != null }
            ?: treeNodes.values.firstOrNull()
            ?: return rootId

        val deleteVal = deleteTargetNode.value
        val targetId = deleteTargetNode.id
        val layoutRes = layoutOf(treeNodes, rootId)

        // Line 2: Located target node
        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = layoutRes.nodes,
                edges = layoutRes.edges,
                activeNodeId = targetId.toString(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 2,
            variables = mapOf("operation" to "delete($deleteVal)", "targetNode" to deleteVal.toString()),
            variableWatches = listOf(
                VariableWatch("op", "delete($deleteVal)", SemanticTone.MUTATION_CORAL),
                VariableWatch("target", deleteVal.toString(), SemanticTone.MUTATION_CORAL)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.COMPARE,
                phaseTitle = "DELETE($deleteVal) · INSPECT CHILDREN",
                headline = "Located target node $deleteVal for deletion",
                causalReason = if (deleteTargetNode.leftId != null && deleteTargetNode.rightId != null) {
                    "Node $deleteVal has 2 children, so we cannot simply splice it out without breaking the tree."
                } else {
                    "Node $deleteVal has at most 1 child, so it can be removed or spliced directly."
                },
                canvasCallouts = persistentListOf(
                    CanvasCallout("DELETE $deleteVal", CalloutAnchor.NodeId(targetId.toString()), SemanticTone.MUTATION_CORAL)
                )
            )
        )

        if (deleteTargetNode.leftId != null && deleteTargetNode.rightId != null) {
            // Find In-Order Predecessor (max of left subtree)
            var predId = deleteTargetNode.leftId!!
            while (treeNodes.getValue(predId).rightId != null) {
                predId = treeNodes.getValue(predId).rightId!!
            }
            val predVal = treeNodes.getValue(predId).value

            // Find In-Order Successor (min of right subtree)
            var succId = deleteTargetNode.rightId!!
            var succParentId = targetId
            while (treeNodes.getValue(succId).leftId != null) {
                succParentId = succId
                succId = treeNodes.getValue(succId).leftId!!
            }
            val succNode = treeNodes.getValue(succId)
            val succVal = succNode.value

            // Line 4: Highlight BOTH candidates (Predecessor vs Successor) via candidateNodeIds
            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = layoutRes.nodes,
                    edges = layoutRes.edges,
                    activeNodeId = targetId.toString(),
                    visitedNodeIds = persistentSetOf(targetId.toString()),
                    candidateNodeIds = persistentSetOf(predId.toString(), succId.toString()),
                    showBalanceMetrics = false
                ),
                activeLineIndex = 4,
                variables = mapOf("operation" to "delete($deleteVal)", "predecessor" to predVal.toString(), "successor" to succVal.toString()),
                variableWatches = listOf(
                    VariableWatch("op", "delete($deleteVal)", SemanticTone.MUTATION_CORAL),
                    VariableWatch("predecessor", predVal.toString(), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("successor", succVal.toString(), SemanticTone.RESOLVED_MINT)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.SelectBranch(succId.toString()),
                narrative = StepNarrative(
                    category = StepActionCategory.COMPARE,
                    phaseTitle = "2-CHILD TIE-BREAKER · PRED vs SUCC",
                    headline = "Candidates for $deleteVal: Predecessor $predVal (left max) vs Successor $succVal (right min)",
                    causalReason = "Both $predVal and $succVal preserve Left < Node < Right. Standard BST convention picks In-Order Successor ($succVal).",
                    challengePrompt = "Deleting 2-child node $deleteVal. Select the In-Order Successor ($succVal) to replace it.",
                    challengeWrongHint = "Standard BST deletion chooses the In-Order Successor (minimum of right subtree = $succVal), not Predecessor $predVal.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("PRED $predVal", CalloutAnchor.NodeId(predId.toString()), SemanticTone.FOCUS_VIOLET),
                        CanvasCallout("SUCC $succVal", CalloutAnchor.NodeId(succId.toString()), SemanticTone.RESOLVED_MINT)
                    )
                )
            )

            // Line 5: Lock In-Order Successor
            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = layoutRes.nodes,
                    edges = layoutRes.edges,
                    activeNodeId = succId.toString(),
                    visitedNodeIds = persistentSetOf(targetId.toString(), succId.toString()),
                    candidateNodeIds = persistentSetOf(succId.toString()),
                    showBalanceMetrics = false
                ),
                activeLineIndex = 5,
                variables = mapOf("operation" to "delete($deleteVal)", "successor" to succVal.toString()),
                variableWatches = listOf(
                    VariableWatch("op", "delete($deleteVal)", SemanticTone.MUTATION_CORAL),
                    VariableWatch("chosen", "Successor $succVal", SemanticTone.RESOLVED_MINT)
                ),
                hapticCue = HapticCue.TICK,
                narrative = StepNarrative(
                    category = StepActionCategory.BRANCH,
                    phaseTitle = "DELETE($deleteVal) · SUCCESSOR $succVal",
                    headline = "Selected In-Order Successor $succVal (min of right subtree)",
                    causalReason = "Because $succVal is the smallest value > $deleteVal, every left node is < $succVal and every remaining right node is > $succVal."
                )
            )

            // Line 6: Copy successor value and splice out successor leaf
            accumulator.incMutations()
            deleteTargetNode.value = succVal
            val succParent = treeNodes.getValue(succParentId)
            if (succParentId == targetId) {
                succParent.rightId = succNode.rightId
            } else {
                succParent.leftId = succNode.rightId
            }
            treeNodes.remove(succId)

            val postDelLayout = layoutOf(treeNodes, rootId)
            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = postDelLayout.nodes,
                    edges = postDelLayout.edges,
                    activeNodeId = targetId.toString(),
                    showBalanceMetrics = false
                ),
                activeLineIndex = 6,
                variables = mapOf("operation" to "delete($deleteVal)", "remainingNodes" to treeNodes.size.toString()),
                variableWatches = listOf(
                    VariableWatch("replaced", "$deleteVal -> $succVal", SemanticTone.RESOLVED_MINT),
                    VariableWatch("nodes", treeNodes.size.toString(), SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.SWAP_THUD,
                narrative = StepNarrative(
                    category = StepActionCategory.SWAP,
                    phaseTitle = "DELETE($deleteVal) · SPLICED",
                    headline = "Replaced $deleteVal with $succVal and removed successor leaf",
                    causalReason = "BST invariant remains intact with ${treeNodes.size} remaining nodes."
                )
            )
        } else {
            val childId = deleteTargetNode.leftId ?: deleteTargetNode.rightId
            val parentNode = treeNodes.values.firstOrNull { it.leftId == targetId || it.rightId == targetId }
            accumulator.incMutations()
            if (parentNode != null) {
                if (parentNode.leftId == targetId) parentNode.leftId = childId
                else parentNode.rightId = childId
            } else {
                rootId = childId
            }
            treeNodes.remove(targetId)

            val postDelLayout = layoutOf(treeNodes, rootId)
            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = postDelLayout.nodes,
                    edges = postDelLayout.edges,
                    showBalanceMetrics = false
                ),
                activeLineIndex = 3,
                variables = mapOf("operation" to "delete($deleteVal)", "remainingNodes" to treeNodes.size.toString()),
                variableWatches = listOf(
                    VariableWatch("removed", deleteVal.toString(), SemanticTone.MUTATION_CORAL),
                    VariableWatch("nodes", treeNodes.size.toString(), SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.SWAP_THUD,
                narrative = StepNarrative(
                    category = StepActionCategory.WRITE,
                    phaseTitle = "DELETE($deleteVal) · SPLICE",
                    headline = "Removed $deleteVal and connected its child directly to parent",
                    causalReason = "Leaf / 1-child deletion splices out in O(1) without affecting BST order."
                )
            )
        }

        return rootId
    }

    private fun generateInOrderVariant(initialState: VisualStructureState.HierarchyTreeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val values = extractValues(initialState)
        val (treeNodes, rootId) = buildQuietTree(values)
        val layoutRes = layoutOf(treeNodes, rootId)

        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = layoutRes.nodes,
                edges = layoutRes.edges,
                activeNodeId = rootId?.toString(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 1,
            variableWatches = listOf(VariableWatch("op", "inOrder(root)", SemanticTone.FOCUS_VIOLET)),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "IN-ORDER TRAVERSAL · L -> N -> R",
                headline = "Begin In-Order traversal from root",
                causalReason = "Visiting Left subtree, then Node, then Right subtree emits BST keys in strictly ascending order."
            )
        )

        val traversalOrder = mutableListOf<String>()
        val emittedValues = mutableListOf<Int>()

        fun traverse(id: Uuid?) {
            if (id == null || accumulator.frameCount >= AlgorithmGenerator.MAX_FRAMES - 2) return
            val node = treeNodes[id] ?: return
            traverse(node.leftId)

            traversalOrder.add(id.toString())
            emittedValues.add(node.value)
            accumulator.incComparisons()

            accumulator.emitFrame(
                structureState = VisualStructureState.HierarchyTreeState(
                    nodes = layoutRes.nodes,
                    edges = layoutRes.edges,
                    activeNodeId = id.toString(),
                    visitedNodeIds = traversalOrder.toImmutableSet(),
                    traversalOrderIds = traversalOrder.toImmutableList(),
                    showBalanceMetrics = false
                ),
                activeLineIndex = 3,
                variableWatches = listOf(
                    VariableWatch("visit", node.value.toString(), SemanticTone.RESOLVED_MINT),
                    VariableWatch("emitted", emittedValues.size.toString(), SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.TICK,
                narrative = StepNarrative(
                    category = StepActionCategory.INVARIANT_LOCKED,
                    phaseTitle = "VISIT · ${node.value}",
                    headline = "Record ${node.value} (#${emittedValues.size} in sorted output)",
                    causalReason = "Entire left subtree of ${node.value} has been visited, so ${node.value} is the next smallest key.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout("#${emittedValues.size}: ${node.value}", CalloutAnchor.NodeId(id.toString()), SemanticTone.RESOLVED_MINT)
                    )
                )
            )

            traverse(node.rightId)
        }

        traverse(rootId)

        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = layoutRes.nodes,
                edges = layoutRes.edges,
                visitedNodeIds = traversalOrder.toImmutableSet(),
                traversalOrderIds = traversalOrder.toImmutableList(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 5,
            variableWatches = listOf(
                VariableWatch("status", "Sorted Output", SemanticTone.RESOLVED_MINT),
                VariableWatch("count", emittedValues.size.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "IN-ORDER · COMPLETE",
                headline = "In-Order traversal emitted ${emittedValues.size} strictly sorted values",
                causalReason = "Ascending output proves the Left < Node < Right BST invariant holds at every node."
            )
        )
        return accumulator.build()
    }

    /**
     * Backward-compatible 4-phase BST sequence invoked by 1-arg [generateFrames].
     */
    private fun generateFullTour(initialState: VisualStructureState.HierarchyTreeState): ImmutableList<AlgorithmFrame> {
        val accumulator = FrameAccumulator(algorithmId)
        val initialValues = extractValues(initialState)
        val treeNodes = mutableMapOf<Uuid, MutableNode>()

        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = persistentListOf(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 1,
            variableWatches = listOf(VariableWatch("op", "BST Tour", SemanticTone.FOCUS_VIOLET)),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "BST · BUILD & OPERATIONS",
                headline = "Build BST, then demonstrate Search, 2-Child Delete, and In-Order",
                causalReason = "Every node enforces Left subtree < Node.value < Right subtree."
            )
        )

        var rootId = emitInsertSequence(accumulator, initialValues, treeNodes, null)
        val searchTarget = initialValues.getOrNull(1) ?: initialValues.first()
        emitSearchPhase(accumulator, treeNodes, rootId, searchTarget, lineStart = 2)
        rootId = emitDeletePhase(accumulator, treeNodes, rootId)

        val traversalOrder = mutableListOf<String>()
        fun inOrder(id: Uuid?) {
            if (id == null) return
            val n = treeNodes[id] ?: return
            inOrder(n.leftId)
            traversalOrder.add(id.toString())
            inOrder(n.rightId)
        }
        inOrder(rootId)

        val finalLayout = layoutOf(treeNodes, rootId)
        accumulator.emitFrame(
            structureState = VisualStructureState.HierarchyTreeState(
                nodes = finalLayout.nodes,
                edges = finalLayout.edges,
                traversalOrderIds = traversalOrder.toImmutableList(),
                visitedNodeIds = traversalOrder.toImmutableSet(),
                showBalanceMetrics = false
            ),
            activeLineIndex = 6,
            variableWatches = listOf(
                VariableWatch("status", "BST Invariant Verified", SemanticTone.RESOLVED_MINT),
                VariableWatch("nodes", treeNodes.size.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = HapticCue.SUCCESS_LOCK,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = "COMPLETE · IN-ORDER VERIFIED",
                headline = "In-Order traversal confirms all ${treeNodes.size} nodes are strictly sorted",
                causalReason = "BST insert, search, and 2-child Successor deletion all preserved Left < Node < Right."
            )
        )

        return accumulator.build()
    }
}
