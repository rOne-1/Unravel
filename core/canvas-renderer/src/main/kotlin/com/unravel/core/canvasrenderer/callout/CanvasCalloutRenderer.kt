package com.unravel.core.canvasrenderer.callout

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.unravel.core.designsystem.theme.UnravelColors
import com.unravel.core.engine.model.SemanticTone

/**
 * Zero-allocation spatial callout rendering primitives shared across all 4 Unravel canvases (WP-66 / Guardrail 3).
 * All callers pass `remember`-cached [Path], [PathEffect], [CornerRadius], and [TextStyle] instances
 * so zero heap allocations occur inside `onDraw`.
 */
object CanvasCalloutRenderer {

    /**
     * Resolves a [SemanticTone] to its canonical `:core:design-system` color token.
     */
    fun resolveToneColor(tone: SemanticTone, colors: UnravelColors): Color = when (tone) {
        SemanticTone.NEUTRAL -> colors.textTelemetry
        SemanticTone.FOCUS_VIOLET -> colors.electricVioletBright
        SemanticTone.MUTATION_CORAL -> colors.coralFlame
        SemanticTone.RESOLVED_MINT -> colors.neonMint
    }

    /**
     * Pure bounding-box clamping math ensuring every spatial callout pill stays strictly inside
     * `[0, viewportWidth] x [0, viewportHeight]` and never clips off-screen.
     */
    fun clampPillRect(
        desiredCenterX: Float,
        desiredTopY: Float,
        pillWidth: Float,
        pillHeight: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        marginPx: Float = 4f
    ): Rect {
        if (viewportWidth <= 0f || viewportHeight <= 0f) return Rect.Zero
        val effectiveW = pillWidth.coerceAtMost(viewportWidth)
        val effectiveH = pillHeight.coerceAtMost(viewportHeight)
        val maxLeft = (viewportWidth - effectiveW - marginPx).coerceAtLeast(0f)
        val minLeft = marginPx.coerceAtMost(maxLeft)
        val maxTop = (viewportHeight - effectiveH - marginPx).coerceAtLeast(0f)
        val minTop = marginPx.coerceAtMost(maxTop)

        val left = (desiredCenterX - effectiveW / 2f).coerceIn(minLeft, maxLeft)
        val top = desiredTopY.coerceIn(minTop, maxTop)
        return Rect(left = left, top = top, right = left + effectiveW, bottom = top + effectiveH)
    }

    /**
     * Computes a horizontally & vertically clamped Tier 1 pointer badge [Rect] inside
     * `[padLeftPx + edgeMarginPx, viewportWidth - padRightPx - edgeMarginPx]` (WP-83 / JC-55).
     */
    fun computeClampedPointerBadgeRect(
        barCenterX: Float,
        barTop: Float,
        badgeWidth: Float,
        badgeHeight: Float,
        padLeftPx: Float,
        padTopPx: Float,
        padRightPx: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        gapAboveBarPx: Float,
        edgeMarginPx: Float = 2f
    ): Rect {
        val minLeft = padLeftPx + edgeMarginPx
        val maxLeft = (viewportWidth - padRightPx - badgeWidth - edgeMarginPx).coerceAtLeast(minLeft)
        val left = (barCenterX - badgeWidth / 2f).coerceIn(minLeft, maxLeft)
        val minTop = padTopPx + edgeMarginPx
        val maxTop = (viewportHeight - badgeHeight - edgeMarginPx).coerceAtLeast(minTop)
        val top = (barTop - badgeHeight - gapAboveBarPx).coerceIn(minTop, maxTop)
        return Rect(left = left, top = top, right = left + badgeWidth, bottom = top + badgeHeight)
    }

    /**
     * Pure zero-allocation Tier 2 callout vertical lane resolver (WP-83 / JC-55).
     * Guarantees 0px vertical intersection against an obstacle badge band `[obstacleTop..obstacleBottom]`:
     * prefers stacking cleanly above `obstacleTop - pillHeight - gapPx`, and flips below
     * `obstacleBottom + gapPx` if top viewport clamping would push Tier 2 back onto Tier 1.
     */
    fun computeDeCollidedCalloutTopY(
        desiredTopY: Float,
        pillHeight: Float,
        hasObstacle: Boolean,
        obstacleTop: Float,
        obstacleBottom: Float,
        minTopPx: Float,
        maxBottomPx: Float,
        gapPx: Float
    ): Float {
        val clampedMaxTop = (maxBottomPx - pillHeight).coerceAtLeast(minTopPx)
        val clampedDesired = desiredTopY.coerceIn(minTopPx, clampedMaxTop)
        if (!hasObstacle) return clampedDesired

        val overlapsObstacle = (clampedDesired < obstacleBottom) && (clampedDesired + pillHeight > obstacleTop)
        if (!overlapsObstacle) return clampedDesired

        val aboveTop = obstacleTop - pillHeight - gapPx
        if (aboveTop >= minTopPx) {
            return aboveTop
        }

        val belowTop = obstacleBottom + gapPx
        return belowTop.coerceAtMost(clampedMaxTop)
    }

    /**
     * Draws a compact frosted-glass spatial callout pill clamped inside the active viewport.
     */
    fun DrawScope.drawCalloutPill(
        label: String,
        desiredCenterX: Float,
        desiredTopY: Float,
        tone: SemanticTone,
        colors: UnravelColors,
        textMeasurer: TextMeasurer,
        textStyle: TextStyle,
        cornerRadius: CornerRadius
    ): Rect {
        val measured = textMeasurer.measure(label, style = textStyle)
        val hPad = 8.dp.toPx()
        val vPad = 3.dp.toPx()
        val pillW = measured.size.width + hPad * 2f
        val pillH = measured.size.height + vPad * 2f
        val rect = clampPillRect(
            desiredCenterX = desiredCenterX,
            desiredTopY = desiredTopY,
            pillWidth = pillW,
            pillHeight = pillH,
            viewportWidth = size.width,
            viewportHeight = size.height,
            marginPx = 4.dp.toPx()
        )
        val accentColor = resolveToneColor(tone, colors)

        drawRoundRect(
            color = colors.surfaceGlass,
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            cornerRadius = cornerRadius
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            cornerRadius = cornerRadius,
            style = Stroke(width = 1.dp.toPx())
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(
                rect.left + (rect.width - measured.size.width) / 2f,
                rect.top + (rect.height - measured.size.height) / 2f
            )
        )
        return rect
    }

    /**
     * Draws a subtle connecting bracket above two array bars plus a centered comparison callout pill.
     */
    fun DrawScope.drawPairBracketCallout(
        label: String,
        leftCenterX: Float,
        rightCenterX: Float,
        anchorTopY: Float,
        tone: SemanticTone,
        colors: UnravelColors,
        textMeasurer: TextMeasurer,
        textStyle: TextStyle,
        cornerRadius: CornerRadius,
        cachedPath: Path,
        hasPointerObstacle: Boolean = false,
        obstacleTopY: Float = anchorTopY,
        obstacleBottomY: Float = anchorTopY,
        minTopPx: Float = 4.dp.toPx()
    ) {
        val accentColor = resolveToneColor(tone, colors)
        val x1 = minOf(leftCenterX, rightCenterX)
        val x2 = maxOf(leftCenterX, rightCenterX)
        val midX = (x1 + x2) / 2f

        val measured = textMeasurer.measure(label, style = textStyle)
        val pillH = measured.size.height + 6.dp.toPx()
        val gapPx = 6.dp.toPx()

        val effectiveAnchorTop = if (hasPointerObstacle) minOf(anchorTopY, obstacleTopY) else anchorTopY
        val bracketTopY = (effectiveAnchorTop - 8.dp.toPx()).coerceAtLeast(minTopPx + pillH + 4.dp.toPx())
        val tickBottomY = (bracketTopY + 5.dp.toPx()).coerceAtMost(size.height)

        cachedPath.reset()
        cachedPath.moveTo(x1, tickBottomY)
        cachedPath.lineTo(x1, bracketTopY)
        cachedPath.lineTo(x2, bracketTopY)
        cachedPath.lineTo(x2, tickBottomY)

        drawPath(
            path = cachedPath,
            color = accentColor.copy(alpha = 0.85f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        )

        val resolvedTopY = computeDeCollidedCalloutTopY(
            desiredTopY = bracketTopY - pillH - 2.dp.toPx(),
            pillHeight = pillH,
            hasObstacle = hasPointerObstacle,
            obstacleTop = obstacleTopY,
            obstacleBottom = obstacleBottomY,
            minTopPx = minTopPx,
            maxBottomPx = size.height - 4.dp.toPx(),
            gapPx = gapPx
        )

        drawCalloutPill(
            label = label,
            desiredCenterX = midX,
            desiredTopY = resolvedTopY,
            tone = tone,
            colors = colors,
            textMeasurer = textMeasurer,
            textStyle = textStyle,
            cornerRadius = cornerRadius
        )
    }

    /**
     * Draws a dashed horizontal threshold reference line (e.g., Binary Search `TARGET = 79`)
     * with a right-aligned clamped badge pill.
     */
    fun DrawScope.drawHorizontalThresholdCallout(
        label: String,
        thresholdY: Float,
        leftX: Float,
        rightX: Float,
        tone: SemanticTone,
        colors: UnravelColors,
        textMeasurer: TextMeasurer,
        textStyle: TextStyle,
        cornerRadius: CornerRadius,
        cachedDashEffect: PathEffect
    ) {
        val clampedY = thresholdY.coerceIn(8.dp.toPx(), (size.height - 8.dp.toPx()).coerceAtLeast(8.dp.toPx()))
        val accentColor = resolveToneColor(tone, colors)

        drawLine(
            color = accentColor.copy(alpha = 0.75f),
            start = Offset(leftX, clampedY),
            end = Offset(rightX, clampedY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = cachedDashEffect
        )

        drawCalloutPill(
            label = label,
            desiredCenterX = rightX - 40.dp.toPx(),
            desiredTopY = clampedY - 20.dp.toPx(),
            tone = tone,
            colors = colors,
            textMeasurer = textMeasurer,
            textStyle = textStyle,
            cornerRadius = cornerRadius
        )
    }
}
