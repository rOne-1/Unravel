package com.unravel.core.canvasrenderer.linked

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.unravel.core.canvasrenderer.accessibility.CanvasAccessibilityAction
import com.unravel.core.canvasrenderer.accessibility.ColorBlindSymbolRenderer.drawCheckmarkGlyph
import com.unravel.core.canvasrenderer.accessibility.ColorBlindSymbolRenderer.drawSwapGlyph
import com.unravel.core.canvasrenderer.accessibility.buildCanvasAccessibilitySummary
import com.unravel.core.canvasrenderer.accessibility.canvasAccessibilitySemantics
import com.unravel.core.canvasrenderer.callout.CanvasCalloutRenderer.drawCalloutPill
import com.unravel.core.designsystem.accessibility.CalmMotion
import com.unravel.core.designsystem.accessibility.LocalCalmMotion
import com.unravel.core.designsystem.accessibility.LocalColorBlindSymbols
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.CalloutAnchor
import com.unravel.core.engine.model.CanvasCallout
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.LinkedNode
import com.unravel.core.engine.model.VisualStructureState.LinkedNodeState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * High-performance Compose Canvas rendering linked lists, Floyd orbital rings,
 * Stack/Queue containers with tensioned Bézier spline links, and dashed ghost splines
 * for severed pointers (`severedLinkIds`).
 * Strictly adheres to ZERO heap allocations during `onDraw`.
 */
@Composable
fun LinkedNodeCanvas(
    state: LinkedNodeState,
    modifier: Modifier = Modifier,
    onNodeTap: ((String) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    callouts: ImmutableList<CanvasCallout> = persistentListOf(),
    customActions: ImmutableList<CanvasAccessibilityAction> = persistentListOf(),
    accessibilityLens: ExperienceLens = ExperienceLens.EVERYDAY
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val textMeasurer = rememberTextMeasurer()
    val colorBlindSymbols = LocalColorBlindSymbols.current
    val calmMotionPref = LocalCalmMotion.current
    val systemAnimScale = CalmMotion.rememberSystemAnimatorDurationScale()
    val ringDurationMs = CalmMotion.resolveDurationMs(600, calmMotionPref, systemAnimScale)
    val accessibilitySummary = remember(state, accessibilityLens) {
        buildCanvasAccessibilitySummary(state, accessibilityLens)
    }

    val padLeftPx = with(density) { contentPadding.calculateStartPadding(layoutDirection).toPx() }
    val padRightPx = with(density) { contentPadding.calculateEndPadding(layoutDirection).toPx() }
    val padTopPx = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }

    // Pre-allocated reusable paths & effects to guarantee ZERO heap allocations in onDraw
    val cachedSplinePath = remember { Path() }
    val cachedArrowPath = remember { Path() }
    val cachedSymbolPath = remember { Path() }
    val dashedSeveredEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val badgeCornerRadiusObj = remember(density) {
        val r = with(density) { 4.dp.toPx() }
        CornerRadius(r, r)
    }

    // Text styles
    val nodeTextStyle = remember(colors.textPrimary, typography.nodeValueLabel) {
        typography.nodeValueLabel.copy(color = colors.textPrimary)
    }
    val badgeTextStyle = remember(colors.textPrimary, typography.hudMicroLabel) {
        typography.hudMicroLabel.copy(color = colors.textPrimary)
    }

    val ringPulse = remember { Animatable(0f) }
    LaunchedEffect(state.isCycleDetected, ringDurationMs) {
        if (state.isCycleDetected) {
            if (ringDurationMs <= 0) {
                ringPulse.snapTo(1f)
            } else {
                ringPulse.animateTo(targetValue = 1f, animationSpec = tween(durationMillis = ringDurationMs))
            }
        } else {
            ringPulse.snapTo(0f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .canvasAccessibilitySemantics(
                summary = accessibilitySummary,
                customActions = customActions
            )
            .pointerInput(state, padLeftPx, padTopPx, padRightPx, padBottomPx, onNodeTap) {
                detectTapGestures { tapOffset ->
                    val layout = LinkedNodeLayoutCalculator.calculateLayout(
                        state, size.width.toFloat(), size.height.toFloat(),
                        padLeftPx, padTopPx, padRightPx, padBottomPx
                    )
                    for ((id, pos) in layout.nodePositions) {
                        val dx = tapOffset.x - pos.x
                        val dy = tapOffset.y - pos.y
                        if (dx * dx + dy * dy <= layout.nodeRadius * layout.nodeRadius) {
                            onNodeTap?.invoke(id)
                            break
                        }
                    }
                }
            }
    ) {
        val layout = LinkedNodeLayoutCalculator.calculateLayout(
            state, size.width, size.height,
            padLeftPx, padTopPx, padRightPx, padBottomPx
        )
        val nodePositions = layout.nodePositions
        val nodeRadius = layout.nodeRadius

        // 1. Draw Floyd Orbital Loop Guide Ring
        if (layout.mode == LinkedNodeLayoutCalculator.ContainerMode.FLOYD_ORBITAL &&
            layout.orbitCenter != null && layout.orbitRadius != null
        ) {
            drawCircle(
                color = colors.structuralSlateMuted,
                radius = layout.orbitRadius,
                center = layout.orbitCenter,
                style = Stroke(width = 2.dp.toPx())
            )

            val slowNodeId = state.pointers["slow"] ?: state.pointers["1-Step"]
            val fastNodeId = state.pointers["fast"] ?: state.pointers["2-Step"]

            if (slowNodeId != null && nodePositions.containsKey(slowNodeId)) {
                drawCircle(
                    color = colors.electricVioletBright,
                    radius = nodeRadius + 6.dp.toPx(),
                    center = nodePositions.getValue(slowNodeId),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            if (fastNodeId != null && nodePositions.containsKey(fastNodeId)) {
                drawCircle(
                    color = if (state.isCycleDetected) colors.coralFlame else colors.neonMint,
                    radius = nodeRadius + 11.dp.toPx(),
                    center = nodePositions.getValue(fastNodeId),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // 2. Draw Dashed Ghost Splines for Severed Pointers (severedLinkIds)
        for (severed in layout.severedLinks) {
            cachedSplinePath.reset()
            cachedSplinePath.moveTo(severed.start.x, severed.start.y)
            cachedSplinePath.quadraticTo(severed.control.x, severed.control.y, severed.end.x, severed.end.y)
            drawPath(
                path = cachedSplinePath,
                color = colors.structuralSlate.copy(alpha = 0.65f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = dashedSeveredEffect
                )
            )
        }

        // 3. Draw Tensioned Quadratic Bézier Spline Links
        for (link in layout.links) {
            val strokeColor = when {
                link.isMutating -> colors.coralFlame
                link.isActive -> colors.electricVioletBright
                link.isCycleLoop -> colors.coralFlame
                else -> colors.structuralSlate
            }
            val strokeWidth = if (link.isActive || link.isMutating || link.isCycleLoop) 3.dp.toPx() else 2.dp.toPx()

            cachedSplinePath.reset()
            cachedSplinePath.moveTo(link.start.x, link.start.y)
            cachedSplinePath.quadraticTo(link.control.x, link.control.y, link.end.x, link.end.y)

            drawPath(
                path = cachedSplinePath,
                color = strokeColor,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            drawArrowhead(
                tip = link.end,
                from = link.control,
                color = strokeColor,
                path = cachedArrowPath
            )
        }

        // 4. Draw Nodes
        for (node in state.nodes) {
            val nodeId = node.id.toString()
            val pos = nodePositions[nodeId] ?: continue

            val isLocked = state.lockedNodeIds.contains(nodeId)
            val isCycleEntry = state.isCycleDetected &&
                (state.pointers["cycleEntry"] == nodeId || state.pointers["Loop Start"] == nodeId)
            val isSlowPointer = state.pointers["slow"] == nodeId || state.pointers["1-Step"] == nodeId
            val isFastPointer = state.pointers["fast"] == nodeId || state.pointers["2-Step"] == nodeId
            val isTopOrHead = state.pointers["top"] == nodeId || state.pointers["head"] == nodeId ||
                state.pointers["Top"] == nodeId || state.pointers["Front"] == nodeId

            val fillColor = when {
                isCycleEntry -> colors.coralFlame
                isLocked -> colors.neonMint
                isSlowPointer -> colors.electricVioletBright
                isFastPointer -> colors.neonMint
                isTopOrHead -> colors.electricVioletDeep
                else -> colors.structuralSlate
            }

            drawCircle(color = fillColor, radius = nodeRadius, center = pos)
            drawCircle(
                color = colors.surfaceGlassBorder,
                radius = nodeRadius,
                center = pos,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // WP-93 / JC-63: Color-blind non-color geometric markers inside node bounds
            if (colorBlindSymbols) {
                val markerR = (nodeRadius * 0.24f).coerceIn(3.dp.toPx(), 5.5.dp.toPx())
                if (isCycleEntry) {
                    drawCircle(
                        color = colors.textPrimary.copy(alpha = 0.85f),
                        radius = nodeRadius - 2.5.dp.toPx(),
                        center = pos,
                        style = Stroke(width = 1.4.dp.toPx(), pathEffect = dashedSeveredEffect)
                    )
                    drawSwapGlyph(
                        centerX = pos.x,
                        centerY = pos.y - nodeRadius * 0.52f,
                        radius = markerR,
                        color = colors.canvasVoid,
                        strokeWidthPx = 1.5.dp.toPx(),
                        cachedPath = cachedSymbolPath
                    )
                } else if (isLocked) {
                    drawCircle(
                        color = colors.canvasVoid.copy(alpha = 0.55f),
                        radius = (nodeRadius - 3.dp.toPx()).coerceAtLeast(1f),
                        center = pos,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    drawCheckmarkGlyph(
                        centerX = pos.x,
                        centerY = pos.y - nodeRadius * 0.52f,
                        radius = markerR,
                        color = colors.canvasVoid,
                        strokeWidthPx = 1.6.dp.toPx(),
                        cachedPath = cachedSymbolPath
                    )
                }
            }

            val textLayoutResult = textMeasurer.measure(node.value.toString(), nodeTextStyle)
            drawText(
                textLayoutResult = textLayoutResult,
                topLeft = Offset(
                    pos.x - (textLayoutResult.size.width / 2f),
                    pos.y - (textLayoutResult.size.height / 2f)
                )
            )
        }

        // 5. Draw Clamped Pointer Badges
        val badgesByNode = state.pointers.entries.groupBy({ it.value }, { it.key })
        for ((nodeId, pointerNames) in badgesByNode) {
            val pos = nodePositions[nodeId] ?: continue
            val label = pointerNames.joinToString(", ")

            val badgeMeasure = textMeasurer.measure(label, badgeTextStyle)
            val badgeWidth = badgeMeasure.size.width + 10.dp.toPx()
            val badgeHeight = badgeMeasure.size.height + 4.dp.toPx()
            val badgeTop = (pos.y - nodeRadius - badgeHeight - 4.dp.toPx())
                .coerceIn(padTopPx + 2.dp.toPx(), (size.height - padBottomPx - badgeHeight).coerceAtLeast(padTopPx))
            val badgeLeft = (pos.x - (badgeWidth / 2f))
                .coerceIn(padLeftPx + 2.dp.toPx(), (size.width - padRightPx - badgeWidth - 2.dp.toPx()).coerceAtLeast(padLeftPx))

            drawRoundRect(
                color = colors.surfaceGlass,
                topLeft = Offset(badgeLeft, badgeTop),
                size = Size(badgeWidth, badgeHeight),
                cornerRadius = badgeCornerRadiusObj
            )
            drawRoundRect(
                color = colors.electricVioletBright,
                topLeft = Offset(badgeLeft, badgeTop),
                size = Size(badgeWidth, badgeHeight),
                cornerRadius = badgeCornerRadiusObj,
                style = Stroke(width = 1.dp.toPx())
            )
            drawText(
                textLayoutResult = badgeMeasure,
                topLeft = Offset(
                    badgeLeft + (badgeWidth - badgeMeasure.size.width) / 2f,
                    badgeTop + (badgeHeight - badgeMeasure.size.height) / 2f
                )
            )
        }

        // 6. Draw Spatial CanvasCallouts (WP-66 — Zero-Allocation)
        for (callout in callouts) {
            when (val anchor = callout.anchor) {
                is CalloutAnchor.NodeId -> {
                    val pos = nodePositions[anchor.nodeId] ?: continue
                    drawCalloutPill(
                        label = callout.label,
                        desiredCenterX = pos.x,
                        desiredTopY = pos.y + nodeRadius + 6.dp.toPx(),
                        tone = callout.tone,
                        colors = colors,
                        textMeasurer = textMeasurer,
                        textStyle = badgeTextStyle,
                        cornerRadius = badgeCornerRadiusObj
                    )
                }
                is CalloutAnchor.Edge -> {
                    val p1 = nodePositions[anchor.fromId] ?: continue
                    val p2 = nodePositions[anchor.toId] ?: continue
                    drawCalloutPill(
                        label = callout.label,
                        desiredCenterX = (p1.x + p2.x) / 2f,
                        desiredTopY = (p1.y + p2.y) / 2f - 10.dp.toPx(),
                        tone = callout.tone,
                        colors = colors,
                        textMeasurer = textMeasurer,
                        textStyle = badgeTextStyle,
                        cornerRadius = badgeCornerRadiusObj
                    )
                }
                else -> Unit
            }
        }
    }
}

private fun DrawScope.drawArrowhead(
    tip: Offset,
    from: Offset,
    color: Color,
    path: Path
) {
    val angle = atan2(tip.y - from.y, tip.x - from.x)
    val arrowLen = 9.dp.toPx()
    val arrowAngle = Math.PI / 6.0

    val x1 = (tip.x - arrowLen * cos(angle - arrowAngle)).toFloat()
    val y1 = (tip.y - arrowLen * sin(angle - arrowAngle)).toFloat()
    val x2 = (tip.x - arrowLen * cos(angle + arrowAngle)).toFloat()
    val y2 = (tip.y - arrowLen * sin(angle + arrowAngle)).toFloat()

    path.reset()
    path.moveTo(tip.x, tip.y)
    path.lineTo(x1, y1)
    path.lineTo(x2, y2)
    path.close()

    drawPath(path, color)
}

@OptIn(ExperimentalUuidApi::class)
@Preview(name = "Linked List Reversal - Dark", widthDp = 360, heightDp = 240)
@Composable
fun PreviewLinkedListCanvas() {
    val id1 = Uuid.random()
    val id2 = Uuid.random()
    val id3 = Uuid.random()

    val nodes = persistentListOf(
        LinkedNode(id = id1, value = 10, nextId = id2),
        LinkedNode(id = id2, value = 20, nextId = id3),
        LinkedNode(id = id3, value = 30, nextId = null)
    )

    UnravelTheme {
        LinkedNodeCanvas(
            state = LinkedNodeState(
                nodes = nodes,
                pointers = persistentMapOf("head" to id1.toString(), "curr" to id2.toString())
            )
        )
    }
}
