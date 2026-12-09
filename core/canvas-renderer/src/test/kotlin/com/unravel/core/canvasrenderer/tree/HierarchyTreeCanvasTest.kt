package com.unravel.core.canvasrenderer.tree

import com.unravel.core.engine.model.TreeEdge
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VisualStructureState.HierarchyTreeState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
class HierarchyTreeCanvasTest {

    @Test
    @DisplayName("HierarchyTree: State contains valid nodes, edges, and coordinates")
    fun testTreeStateIntegrity() {
        val rootId = Uuid.random()
        val leftId = Uuid.random()
        val rightId = Uuid.random()

        val state = HierarchyTreeState(
            nodes = persistentListOf(
                TreeNode(id = rootId, value = 50, leftId = leftId, rightId = rightId, height = 2, balanceFactor = 0, normX = 0.5f, normY = 0.2f),
                TreeNode(id = leftId, value = 30, height = 1, balanceFactor = 0, normX = 0.25f, normY = 0.6f),
                TreeNode(id = rightId, value = 70, height = 1, balanceFactor = 0, normX = 0.75f, normY = 0.6f)
            ),
            edges = persistentListOf(
                TreeEdge(fromId = rootId, toId = leftId),
                TreeEdge(fromId = rootId, toId = rightId)
            ),
            activeNodeId = rootId.toString(),
            visitedNodeIds = persistentSetOf(rootId.toString(), leftId.toString()),
            traversalOrderIds = persistentListOf(leftId.toString(), rootId.toString(), rightId.toString())
        )

        assertEquals(3, state.nodes.size)
        assertEquals(2, state.edges.size)
        assertEquals(rootId.toString(), state.activeNodeId)
        assertEquals(3, state.traversalOrderIds.size)

        // All nodes have valid coordinates within normalized bounds
        state.nodes.forEach { node ->
            assertTrue(node.normX in 0f..1f)
            assertTrue(node.normY in 0f..1f)
            assertTrue(abs(node.balanceFactor) <= 1, "Balanced node BF should be <= 1")
        }
    }

    @Test
    @DisplayName("HierarchyTree: Unbalanced pivot node is correctly flagged for AVL rotation")
    fun testUnbalancedPivotDetection() {
        val pivotId = Uuid.random()
        val childId = Uuid.random()

        val state = HierarchyTreeState(
            nodes = persistentListOf(
                TreeNode(id = pivotId, value = 30, leftId = null, rightId = childId, height = 3, balanceFactor = -2, normX = 0.5f, normY = 0.2f),
                TreeNode(id = childId, value = 40, height = 2, balanceFactor = -1, normX = 0.7f, normY = 0.5f)
            ),
            rotatingSubtreeRootId = pivotId.toString()
        )

        assertEquals(pivotId.toString(), state.rotatingSubtreeRootId)
        val pivotNode = state.nodes.first { it.id == pivotId }
        assertTrue(abs(pivotNode.balanceFactor) >= 2, "Pivot node should have |BF| >= 2")
    }

    @Test
    @DisplayName("TreeViewportLayoutCalculator: Keeps 100% of nodes and tray inside safe bounds at 600dp and 220dp")
    fun testTreeSafeViewportBounds() {
        val rootId = Uuid.random()
        val leftId = Uuid.random()
        val rightId = Uuid.random()
        val state = HierarchyTreeState(
            nodes = persistentListOf(
                TreeNode(id = rootId, value = 50, leftId = leftId, rightId = rightId, height = 2, balanceFactor = 0, normX = 0.5f, normY = 0.0f),
                TreeNode(id = leftId, value = 20, height = 1, balanceFactor = 0, normX = 0.0f, normY = 1.0f),
                TreeNode(id = rightId, value = 80, height = 1, balanceFactor = 0, normX = 1.0f, normY = 1.0f)
            ),
            traversalOrderIds = persistentListOf(leftId.toString(), rootId.toString(), rightId.toString()),
            showBalanceMetrics = true
        )

        for (height in listOf(600f, 220f)) {
            val layout = TreeViewportLayoutCalculator.calculateLayout(
                state = state,
                width = 360f,
                height = height,
                padLeft = 8f,
                padTop = 8f,
                padRight = 8f,
                padBottom = 8f
            )
            val tray = layout.trayRect!!
            assertTrue(tray.top >= 8f && tray.bottom <= height - 8f)
            for ((_, pos) in layout.nodeCenters) {
                assertTrue(pos.x - layout.nodeRadius >= 8f, "Left edge clipped at height=$height")
                assertTrue(pos.x + layout.nodeRadius <= 352f, "Right edge clipped at height=$height")
                assertTrue(pos.y - layout.nodeRadius >= 8f, "Top edge clipped at height=$height")
                assertTrue(pos.y + layout.nodeRadius <= tray.top, "Node overlapped traversal tray at height=$height")
            }
        }
    }

    @Test
    @DisplayName("WP-104: TreeBadgeFormatter emits human balance/height badges in EVERYDAY and BF:/h: in TECHNICAL_CODE")
    fun testTreeBadgeFormatterLensParity() {
        val everyday = com.unravel.core.engine.model.ExperienceLens.EVERYDAY
        val technical = com.unravel.core.engine.model.ExperienceLens.TECHNICAL_CODE

        assertEquals("Level", TreeBadgeFormatter.formatBalanceBadge(0, everyday))
        assertEquals("Tilt 2R", TreeBadgeFormatter.formatBalanceBadge(-2, everyday))
        assertEquals("Tilt 1L", TreeBadgeFormatter.formatBalanceBadge(1, everyday))
        assertEquals("3 tall", TreeBadgeFormatter.formatHeightBadge(3, everyday))

        assertEquals("BF:0", TreeBadgeFormatter.formatBalanceBadge(0, technical))
        assertEquals("BF:-2", TreeBadgeFormatter.formatBalanceBadge(-2, technical))
        assertEquals("BF:1", TreeBadgeFormatter.formatBalanceBadge(1, technical))
        assertEquals("h:3", TreeBadgeFormatter.formatHeightBadge(3, technical))
    }
}
