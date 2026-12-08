package com.unravel.core.canvasrenderer.accessibility

import com.unravel.core.canvasrenderer.callout.CanvasCalloutRenderer
import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.ArrayNode
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.LinkedNode
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
class CanvasAccessibilityTest {

    @Test
    @DisplayName("WP-93: All 4 VisualStructureState types build non-blank plain-English TalkBack summaries")
    fun testAllFourStructureAccessibilitySummaries() {
        val arrayState = VisualStructureState.ArrayState(
            items = persistentListOf(
                ArrayNode(id = Uuid.random(), value = 12),
                ArrayNode(id = Uuid.random(), value = 45),
                ArrayNode(id = Uuid.random(), value = 7)
            ),
            sortedIndices = persistentSetOf(2),
            mutatingIndices = persistentSetOf(0, 1),
            pointers = persistentMapOf("Start" to 0, "End" to 2)
        )
        val arrayEveryday = buildCanvasAccessibilitySummary(arrayState, ExperienceLens.EVERYDAY)
        assertTrue(arrayEveryday.contains("Row of 3 items"))
        assertTrue(arrayEveryday.contains("1 locked in final place"))
        assertTrue(arrayEveryday.contains("Changing positions 1 and 2"))
        assertTrue(arrayEveryday.contains("Start at position 1"))
        val arrayTech = buildCanvasAccessibilitySummary(arrayState, ExperienceLens.TECHNICAL_CODE)
        assertTrue(arrayTech.contains("Array of 3 elements"))

        val n1 = LinkedNode(id = Uuid.random(), value = 10)
        val n2 = LinkedNode(id = Uuid.random(), value = 20)
        val linkedState = VisualStructureState.LinkedNodeState(
            nodes = persistentListOf(n1, n2),
            lockedNodeIds = persistentSetOf(n1.id.toString()),
            pointers = persistentMapOf("Here" to n2.id.toString()),
            isCycleDetected = true
        )
        val linkedEveryday = buildCanvasAccessibilitySummary(linkedState, ExperienceLens.EVERYDAY)
        assertTrue(linkedEveryday.contains("Chain of 2 connected items"))
        assertTrue(linkedEveryday.contains("repeating loop"))
        assertTrue(linkedEveryday.contains("Here at 20"))

        val t1 = TreeNode(id = Uuid.random(), value = 50)
        val t2 = TreeNode(id = Uuid.random(), value = 30)
        val treeState = VisualStructureState.HierarchyTreeState(
            nodes = persistentListOf(t1, t2),
            activeNodeId = t1.id.toString(),
            visitedNodeIds = persistentSetOf(t2.id.toString()),
            candidateNodeIds = persistentSetOf(t2.id.toString())
        )
        val treeEveryday = buildCanvasAccessibilitySummary(treeState, ExperienceLens.EVERYDAY)
        assertTrue(treeEveryday.contains("Branching tree with 2 values"))
        assertTrue(treeEveryday.contains("Currently checking 50"))
        assertTrue(treeEveryday.contains("Next choices highlighted: 30"))

        val gridState = GraphLayoutEngine.layoutGrid(
            rows = 3,
            cols = 3,
            obstacles = setOf(1 to 1)
        )
        val gridEveryday = buildCanvasAccessibilitySummary(gridState, ExperienceLens.EVERYDAY)
        assertTrue(gridEveryday.contains("Grid map with 9 spots"))
        assertTrue(gridEveryday.contains("1 blocked walls"))
    }

    @Test
    @DisplayName("WP-93: CanvasAccessibilityAction callbacks fire cleanly for all 4 canvas domains")
    fun testCustomAccessibilityActionCallbacks() {
        val triggered = mutableListOf<String>()
        val actions = persistentListOf(
            CanvasAccessibilityAction("Swap positions 1 and 2") { triggered += "array_swap" },
            CanvasAccessibilityAction("Select node 20") { triggered += "linked_tap" },
            CanvasAccessibilityAction("Pick left branch 30") { triggered += "tree_branch" },
            CanvasAccessibilityAction("Expand spot row 2 col 3") { triggered += "grid_expand" }
        )

        actions.forEach { it.onTrigger() }
        assertEquals(listOf("array_swap", "linked_tap", "tree_branch", "grid_expand"), triggered)
    }

    @Test
    @DisplayName("WP-93: Tier 1 pointer badges and Tier 2 spatial callouts maintain 0px overlap with interior color-blind symbols")
    fun testBadgeAndCalloutNonIntersectionWithColorBlindSymbols() {
        val barTop = 120f
        val badgeRect = CanvasCalloutRenderer.computeClampedPointerBadgeRect(
            barCenterX = 120f,
            barTop = barTop,
            badgeWidth = 64f,
            badgeHeight = 20f,
            padLeftPx = 8f,
            padTopPx = 8f,
            padRightPx = 8f,
            viewportWidth = 360f,
            viewportHeight = 260f,
            gapAboveBarPx = 6f,
            edgeMarginPx = 2f
        )
        val pillH = 22f
        val calloutTopY = CanvasCalloutRenderer.computeDeCollidedCalloutTopY(
            desiredTopY = barTop - pillH - 6f,
            pillHeight = pillH,
            hasObstacle = true,
            obstacleTop = badgeRect.top,
            obstacleBottom = badgeRect.bottom,
            minTopPx = 10f,
            maxBottomPx = 250f,
            gapPx = 6f
        )
        val calloutBottomY = calloutTopY + pillH
        val verticalOverlap = (minOf(calloutBottomY, badgeRect.bottom) - maxOf(calloutTopY, badgeRect.top)).coerceAtLeast(0f)
        assertEquals(0f, verticalOverlap, 1e-3f, "Tier 2 callout must maintain 0px overlap with Tier 1 pointer badge")
        // Interior color-blind glyph sits strictly below barTop (y >= 120f)
        assertTrue(badgeRect.bottom <= barTop, "Pointer badge must stay strictly above bar interior")
    }
}
