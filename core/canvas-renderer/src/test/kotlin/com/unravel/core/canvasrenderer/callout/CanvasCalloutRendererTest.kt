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
}
