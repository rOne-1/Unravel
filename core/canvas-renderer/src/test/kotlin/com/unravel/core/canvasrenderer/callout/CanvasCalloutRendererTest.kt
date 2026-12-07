package com.unravel.core.canvasrenderer.callout

import com.unravel.core.designsystem.theme.UnravelColors
import com.unravel.core.engine.model.SemanticTone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class CanvasCalloutRendererTest {

    @Test
    @DisplayName("clampPillRect keeps callout pills strictly inside [0, width] x [0, height] from all extreme edges")
    fun testClampPillRectNeverClipsOffScreen() {
        val viewports = listOf(Pair(360f, 600f), Pair(360f, 220f), Pair(240f, 180f))
        val extremeTargets = listOf(
            Pair(-50f, -30f),     // far top-left
            Pair(500f, -20f),     // far top-right
            Pair(-40f, 900f),     // far bottom-left
            Pair(500f, 900f),     // far bottom-right
            Pair(180f, 110f)      // center
        )

        for ((w, h) in viewports) {
            for ((cx, ty) in extremeTargets) {
                val rect = CanvasCalloutRenderer.clampPillRect(
                    desiredCenterX = cx,
                    desiredTopY = ty,
                    pillWidth = 96f,
                    pillHeight = 22f,
                    viewportWidth = w,
                    viewportHeight = h,
                    marginPx = 4f
                )
                assertTrue(rect.left >= 0f, "Pill left (${rect.left}) < 0 on ${w}x$h")
                assertTrue(rect.right <= w, "Pill right (${rect.right}) > $w on ${w}x$h")
                assertTrue(rect.top >= 0f, "Pill top (${rect.top}) < 0 on ${w}x$h")
                assertTrue(rect.bottom <= h, "Pill bottom (${rect.bottom}) > $h on ${w}x$h")
            }
        }
    }

    @Test
    @DisplayName("clampPillRect safely constrains pills wider than narrow viewport")
    fun testOversizedPillClampsWithinViewport() {
        val rect = CanvasCalloutRenderer.clampPillRect(
            desiredCenterX = 50f,
            desiredTopY = 50f,
            pillWidth = 400f,
            pillHeight = 30f,
            viewportWidth = 200f,
            viewportHeight = 160f
        )
        assertTrue(rect.left >= 0f)
        assertTrue(rect.right <= 200f)
        assertTrue(rect.top >= 0f)
        assertTrue(rect.bottom <= 160f)
    }

    @Test
    @DisplayName("resolveToneColor maps all SemanticTone entries to canonical UnravelColors tokens")
    fun testSemanticToneColorMapping() {
        val colors = UnravelColors()
        assertEquals(colors.textTelemetry, CanvasCalloutRenderer.resolveToneColor(SemanticTone.NEUTRAL, colors))
        assertEquals(colors.electricVioletBright, CanvasCalloutRenderer.resolveToneColor(SemanticTone.FOCUS_VIOLET, colors))
        assertEquals(colors.coralFlame, CanvasCalloutRenderer.resolveToneColor(SemanticTone.MUTATION_CORAL, colors))
        assertEquals(colors.neonMint, CanvasCalloutRenderer.resolveToneColor(SemanticTone.RESOLVED_MINT, colors))
    }

    @Test
    @DisplayName("WP-83: Pointer badge on rightmost bar (high,pivot) clamps strictly inside [padLeftPx, width - padRightPx]")
    fun testEdgePointerBadgeHorizontalClamping() {
        val badgeRect = CanvasCalloutRenderer.computeClampedPointerBadgeRect(
            barCenterX = 350f,
            barTop = 120f,
            badgeWidth = 92f,
            badgeHeight = 20f,
            padLeftPx = 12f,
            padTopPx = 8f,
            padRightPx = 12f,
            viewportWidth = 360f,
            viewportHeight = 400f,
            gapAboveBarPx = 6f,
            edgeMarginPx = 2f
        )
        assertTrue(badgeRect.left >= 14f, "Badge left (${badgeRect.left}) must respect padLeftPx + edgeMarginPx")
        assertTrue(badgeRect.right <= 346f, "Badge right (${badgeRect.right}) must respect width - padRightPx - edgeMarginPx")
    }

    @Test
    @DisplayName("WP-83: QuickSort Frame 0 (high,pivot + PIVOT = 79) and Bubble Sort (j + 91 > 37) maintain 0px vertical overlap")
    fun testArrayPointerBadgeAndCalloutZeroOverlap() {
        // Tier 1: pointer badge above barTop = 120f
        val pointerRect = CanvasCalloutRenderer.computeClampedPointerBadgeRect(
            barCenterX = 310f,
            barTop = 120f,
            badgeWidth = 78f,
            badgeHeight = 20f,
            padLeftPx = 12f,
            padTopPx = 8f,
            padRightPx = 12f,
            viewportWidth = 360f,
            viewportHeight = 400f,
            gapAboveBarPx = 6f,
            edgeMarginPx = 2f
        )
        // Tier 2: SingleIndex callout ("PIVOT = 79") or PairIndices callout ("91 > 37")
        val pillH = 22f
        val calloutTopY = CanvasCalloutRenderer.computeDeCollidedCalloutTopY(
            desiredTopY = 120f - pillH - 6f,
            pillHeight = pillH,
            hasObstacle = true,
            obstacleTop = pointerRect.top,
            obstacleBottom = pointerRect.bottom,
            minTopPx = 10f,
            maxBottomPx = 396f,
            gapPx = 6f
        )
        val calloutBottomY = calloutTopY + pillH
        val verticalOverlap = (minOf(calloutBottomY, pointerRect.bottom) - maxOf(calloutTopY, pointerRect.top)).coerceAtLeast(0f)
        assertEquals(0f, verticalOverlap, 1e-3f, "Tier 2 callout [$calloutTopY..$calloutBottomY] must have 0px overlap with Tier 1 pointer [${pointerRect.top}..${pointerRect.bottom}]")
    }

    @Test
    @DisplayName("WP-83: AVL Root Node BF:-2 badge and BF=-2 · ROT L callout maintain 0px overlap both with headroom and near top edge")
    fun testAvlBalanceBadgeAndCalloutZeroOverlap() {
        val pillH = 22f
        // Case A: Sufficient headroom above BF:-2 badge (stacks above)
        val bfTopA = 80f
        val hBottomA = 148f
        val topA = CanvasCalloutRenderer.computeDeCollidedCalloutTopY(
            desiredTopY = bfTopA - 10f,
            pillHeight = pillH,
            hasObstacle = true,
            obstacleTop = bfTopA,
            obstacleBottom = hBottomA,
            minTopPx = 10f,
            maxBottomPx = 400f,
            gapPx = 6f
        )
        assertTrue(topA + pillH <= bfTopA - 5.9f, "Callout must stack cleanly above BF badge when headroom exists")

        // Case B: Root node right near padTopPx (flips cleanly below h: label)
        val bfTopB = 18f
        val hBottomB = 86f
        val topB = CanvasCalloutRenderer.computeDeCollidedCalloutTopY(
            desiredTopY = bfTopB - 10f,
            pillHeight = pillH,
            hasObstacle = true,
            obstacleTop = bfTopB,
            obstacleBottom = hBottomB,
            minTopPx = 10f,
            maxBottomPx = 400f,
            gapPx = 6f
        )
        assertTrue(topB >= hBottomB + 5.9f, "Callout must flip cleanly below h: label when top edge blocks upward lift")
    }
}
