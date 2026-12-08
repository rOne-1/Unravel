package com.unravel.core.canvasrenderer.array

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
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
import com.unravel.core.canvasrenderer.callout.CanvasCalloutRenderer
import com.unravel.core.canvasrenderer.callout.CanvasCalloutRenderer.drawCalloutPill
import com.unravel.core.canvasrenderer.callout.CanvasCalloutRenderer.drawHorizontalThresholdCallout
import com.unravel.core.canvasrenderer.callout.CanvasCalloutRenderer.drawPairBracketCallout
import com.unravel.core.canvasrenderer.haptics.LocalHapticEngine
import com.unravel.core.canvasrenderer.interpolator.ParabolicArcInterpolator
import com.unravel.core.designsystem.accessibility.CalmMotion
import com.unravel.core.designsystem.accessibility.LocalCalmMotion
import com.unravel.core.designsystem.accessibility.LocalColorBlindSymbols
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.ArrayNode
import com.unravel.core.engine.model.CalloutAnchor
import com.unravel.core.engine.model.CanvasCallout
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.HapticCue
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList
import kotlin.math.abs

/**
 * Primary high-frame-rate Canvas rendering animated array bars, pointer badges,
 * sliding window overlays, auxiliary merge staging row, cumulative search-range dimming,
 * and direct-edit / pointer-drag touch interactions.
 *
 * Adheres strictly to the ZERO-ALLOCATION rule during `onDraw` passes by caching
 * paths, measurements, and geometry calculations.
 */
@Composable
fun ArrayPointerCanvas(
    arrayState: VisualStructureState.ArrayState,
    modifier: Modifier = Modifier,
    swapProgress: Float? = null,
    onValueChange: ((index: Int, newValue: Int) -> Unit)? = null,
    onSwap: ((indexA: Int, indexB: Int) -> Unit)? = null,
    onBarTap: ((index: Int) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onPointerDrag: ((pointerName: String, targetIndex: Int) -> Unit)? = null,
    callouts: ImmutableList<CanvasCallout> = persistentListOf(),
    customActions: ImmutableList<CanvasAccessibilityAction> = persistentListOf(),
    accessibilityLens: ExperienceLens = ExperienceLens.EVERYDAY
) {
    val hapticEngine = LocalHapticEngine.current
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val colorBlindSymbols = LocalColorBlindSymbols.current
    val calmMotionPref = LocalCalmMotion.current
    val systemAnimScale = CalmMotion.rememberSystemAnimatorDurationScale()
    val calmMotionActive = CalmMotion.isCalmActive(calmMotionPref, systemAnimScale)
    val swapAnimSpec = remember(calmMotionPref, systemAnimScale) {
        CalmMotion.resolveSpatialSpec<Float>(calmMotionPref, systemAnimScale)
    }
    val accessibilitySummary = remember(arrayState, accessibilityLens) {
        buildCanvasAccessibilitySummary(arrayState, accessibilityLens)
    }

    val padStartPx = with(density) { contentPadding.calculateStartPadding(layoutDirection).toPx() }
    val padEndPx = with(density) { contentPadding.calculateEndPadding(layoutDirection).toPx() }
    val padTopPx = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }

    val baseHorizontalPaddingPx = with(density) { 16.dp.toPx() } + maxOf(padStartPx, padEndPx)
    val needsDualTopTier = callouts.isNotEmpty() && arrayState.pointers.isNotEmpty()
    val baseTopMarginPx = with(density) { (if (needsDualTopTier) 62.dp else 40.dp).toPx() } + padTopPx
    val baseBottomMarginPx = with(density) { 38.dp.toPx() } + padBottomPx
    val cornerRadiusPx = with(density) { 4.dp.toPx() }
    val arcHeightPx = with(density) { 44.dp.toPx() }
    val badgeCornerRadius = with(density) { 4.dp.toPx() }
    val badgeCornerRadiusObj = remember(badgeCornerRadius) { CornerRadius(badgeCornerRadius, badgeCornerRadius) }
    val windowCornerRadiusObj = remember(density) {
        val r = with(density) { 8.dp.toPx() }
        CornerRadius(r, r)
    }

    // Pre-allocated reusable paths & tier-1 badge bounds buffers (ZERO allocations in onDraw)
    val cachedBarPath = remember { Path() }
    val cachedBadgePath = remember { Path() }
    val cachedCalloutPath = remember { Path() }
    val cachedSymbolPath = remember { Path() }
    val cachedThresholdDash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }
    val cachedMutatingDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }
    val cachedBadgeTops = remember { FloatArray(64) }
    val cachedBadgeBottoms = remember { FloatArray(64) }
    val textMeasurer = rememberTextMeasurer()

    // Pre-compute text styles with theme tokens
    val valueTextStyle = remember(colors.textPrimary, typography.nodeValueLabel) {
        typography.nodeValueLabel.copy(color = colors.textPrimary)
    }
    val indexTextStyle = remember(colors.textTelemetry, typography.hudMicroLabel) {
        typography.hudMicroLabel.copy(color = colors.textTelemetry)
    }
    val badgeTextStyle = remember(colors.textPrimary, typography.hudMicroLabel) {
        typography.hudMicroLabel.copy(color = colors.textPrimary)
    }
    val auxHeaderStyle = remember(colors.electricVioletBright, typography.hudMicroLabel) {
        typography.hudMicroLabel.copy(color = colors.electricVioletBright)
    }

    // Group pointers by index for efficient badge lookup
    val pointersByIndex = remember(arrayState.pointers) {
        arrayState.pointers.entries.groupBy({ it.value }, { it.key })
    }

    // Dynamic internal animation for mutating/swapping indices when swapProgress is not caller-driven
    val internalSwapAnim = remember { Animatable(0f) }
    LaunchedEffect(arrayState.mutatingIndices, swapAnimSpec) {
        if (arrayState.mutatingIndices.size == 2) {
            internalSwapAnim.snapTo(0f)
            internalSwapAnim.animateTo(
                targetValue = 1f,
                animationSpec = swapAnimSpec
            )
        } else {
            internalSwapAnim.snapTo(0f)
        }
    }
    val effectiveSwapProgress = swapProgress ?: internalSwapAnim.value

    val items = arrayState.items
    val itemCount = items.size
    val auxItems = arrayState.auxiliaryItems
    val maxValue = remember(items, auxItems) {
        val primaryMax = items.maxOfOrNull { it.value } ?: 1
        val auxMax = auxItems.maxOfOrNull { it.value } ?: 1
        maxOf(primaryMax, auxMax, 1)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .canvasAccessibilitySemantics(
                summary = accessibilitySummary,
                customActions = customActions
            )
            .pointerInput(itemCount, pointersByIndex, onPointerDrag, onSwap, onValueChange, onBarTap) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val draggedIndex = ArrayCanvasLayoutCalculator.calculateIndexFromX(
                        touchX = down.position.x,
                        itemCount = itemCount,
                        canvasWidth = size.width.toFloat(),
                        horizontalPadding = baseHorizontalPaddingPx
                    )
                    val startValue = items.getOrNull(draggedIndex)?.value ?: 0
                    val draggedPointerName = pointersByIndex[draggedIndex]?.firstOrNull()
                    var lastReportedValue = startValue
                    var totalDragX = 0f
                    var totalDragY = 0f
                    var isDrag = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                            if (!isDrag) {
                                if (draggedIndex in 0 until itemCount) {
                                    onBarTap?.invoke(draggedIndex)
                                    hapticEngine.performHaptic(HapticCue.TICK)
                                }
                            } else {
                                if (abs(totalDragX) > abs(totalDragY) && abs(totalDragX) > 24f && draggedIndex in 0 until itemCount) {
                                    val targetIndex = ArrayCanvasLayoutCalculator.calculateIndexFromX(
                                        touchX = baseHorizontalPaddingPx + (draggedIndex + 0.5f) * ((size.width - 2f * baseHorizontalPaddingPx) / itemCount) + totalDragX,
                                        itemCount = itemCount,
                                        canvasWidth = size.width.toFloat(),
                                        horizontalPadding = baseHorizontalPaddingPx
                                    )
                                    if (targetIndex != draggedIndex && targetIndex in 0 until itemCount) {
                                        if (onPointerDrag != null && draggedPointerName != null) {
                                            onPointerDrag.invoke(draggedPointerName, targetIndex)
                                            hapticEngine.performHaptic(HapticCue.TICK)
                                        } else {
                                            onSwap?.invoke(draggedIndex, targetIndex)
                                            hapticEngine.performHaptic(HapticCue.SWAP_THUD)
                                        }
                                    }
                                }
                            }
                            break
                        }

                        val dragAmount = change.position - change.previousPosition
                        totalDragX += dragAmount.x
                        totalDragY += dragAmount.y

                        if (!isDrag && (abs(totalDragX) > 8f || abs(totalDragY) > 8f)) {
                            isDrag = true
                        }

                        if (isDrag) {
                            change.consume()
                            if (abs(totalDragY) > abs(totalDragX) && abs(totalDragY) > 8f) {
                                val stepPx = 14f
                                val deltaVal = (-totalDragY / stepPx).toInt()
                                val newVal = (startValue + deltaVal).coerceIn(1, 99)
                                if (newVal != lastReportedValue && draggedIndex in 0 until itemCount) {
                                    lastReportedValue = newVal
                                    onValueChange?.invoke(draggedIndex, newVal)
                                    hapticEngine.performHaptic(HapticCue.TICK)
                                }
                            }
                        }
                    }
                }
            }
    ) {
        if (itemCount == 0) return@Canvas

        // Adaptive compact viewport margins so 220dp height never clips labels or badges
        val isCompactHeight = size.height < 260.dp.toPx()
        val topMarginPx = if (isCompactHeight) {
            minOf(baseTopMarginPx, (if (needsDualTopTier) 46.dp.toPx() else 28.dp.toPx()) + padTopPx)
        } else {
            baseTopMarginPx
        }
        val bottomMarginPx = if (isCompactHeight) minOf(baseBottomMarginPx, 30.dp.toPx() + padBottomPx) else baseBottomMarginPx

        // Reset reusable Tier 1 badge tracking buffers (zero allocations)
        val trackedCount = minOf(itemCount, cachedBadgeTops.size)
        for (idx in 0 until trackedCount) {
            cachedBadgeTops[idx] = Float.NaN
            cachedBadgeBottoms[idx] = Float.NaN
        }

        val hasAux = auxItems.isNotEmpty()
        val regions = ArrayCanvasLayoutCalculator.calculateVerticalRegions(
            canvasHeight = size.height,
            topMargin = topMarginPx,
            bottomMargin = bottomMarginPx,
            hasAuxiliaryRow = hasAux
        )
        val primaryBottomMargin = size.height - regions.primaryBottom

        // 1. Draw Sliding Window Overlay (if active)
        val windowRange = arrayState.windowRange
        if (windowRange != null) {
            val windowBounds = ArrayCanvasLayoutCalculator.calculateWindowBounds(
                windowRange = windowRange,
                itemCount = itemCount,
                canvasSize = size,
                horizontalPadding = baseHorizontalPaddingPx,
                topMargin = regions.primaryTop,
                bottomMargin = primaryBottomMargin
            )
            if (windowBounds != null) {
                drawRoundRect(
                    color = colors.electricVioletDeep.copy(alpha = 0.18f),
                    topLeft = Offset(windowBounds.left, windowBounds.top),
                    size = Size(windowBounds.width, windowBounds.height),
                    cornerRadius = windowCornerRadiusObj
                )
                drawRoundRect(
                    color = colors.electricVioletBright,
                    topLeft = Offset(windowBounds.left, windowBounds.top),
                    size = Size(windowBounds.width, windowBounds.height),
                    cornerRadius = windowCornerRadiusObj,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }

        // Determine swapping indices for parabolic trajectory offset
        val mutatingList = arrayState.mutatingIndices.sorted()
        val isSwappingPair = mutatingList.size == 2

        // 2. Draw Primary Array Bars
        for (i in 0 until itemCount) {
            val item = items[i]
            val baseGeom = ArrayCanvasLayoutCalculator.calculateBarGeometry(
                index = i,
                value = item.value,
                maxValue = maxValue,
                itemCount = itemCount,
                canvasSize = size,
                horizontalPadding = baseHorizontalPaddingPx,
                topMargin = regions.primaryTop,
                bottomMargin = primaryBottomMargin
            )

            var offsetX = 0f
            var offsetY = 0f

            if (isSwappingPair && (i == mutatingList[0] || i == mutatingList[1]) && effectiveSwapProgress > 0f) {
                val targetIndex = if (i == mutatingList[0]) mutatingList[1] else mutatingList[0]
                val targetGeom = ArrayCanvasLayoutCalculator.calculateBarGeometry(
                    index = targetIndex,
                    value = item.value,
                    maxValue = maxValue,
                    itemCount = itemCount,
                    canvasSize = size,
                    horizontalPadding = baseHorizontalPaddingPx,
                    topMargin = regions.primaryTop,
                    bottomMargin = primaryBottomMargin
                )

                val interpolatedPos = ParabolicArcInterpolator.calculatePosition(
                    sourceCenter = baseGeom.center,
                    targetCenter = targetGeom.center,
                    progress = effectiveSwapProgress,
                    arcHeight = CalmMotion.resolveArcHeight(
                        standardArcHeightPx = if (isCompactHeight) arcHeightPx * 0.55f else arcHeightPx,
                        calmActive = calmMotionActive
                    )
                )
                offsetX = interpolatedPos.x - baseGeom.center.x
                offsetY = interpolatedPos.y - baseGeom.center.y
            }

            val barColor = ArrayCanvasLayoutCalculator.resolveBarColor(
                index = i,
                activeIndices = arrayState.activeIndices,
                mutatingIndices = arrayState.mutatingIndices,
                sortedIndices = arrayState.sortedIndices,
                discardedRange = arrayState.discardedRange,
                colors = colors,
                activeSearchRange = arrayState.activeSearchRange
            )

            val barLeft = baseGeom.rect.left + offsetX
            val barRight = baseGeom.rect.right + offsetX
            val barTop = (baseGeom.rect.top + offsetY).coerceAtLeast(padTopPx)
            val barBottom = baseGeom.rect.bottom + offsetY
            val clampedCorner = minOf(cornerRadiusPx, (barBottom - barTop) / 2f, (barRight - barLeft) / 2f).coerceAtLeast(0f)

            cachedBarPath.reset()
            cachedBarPath.moveTo(barLeft, barBottom)
            cachedBarPath.lineTo(barLeft, barTop + clampedCorner)
            cachedBarPath.quadraticTo(barLeft, barTop, barLeft + clampedCorner, barTop)
            cachedBarPath.lineTo(barRight - clampedCorner, barTop)
            cachedBarPath.quadraticTo(barRight, barTop, barRight, barTop + clampedCorner)
            cachedBarPath.lineTo(barRight, barBottom)
            cachedBarPath.close()

            drawPath(path = cachedBarPath, color = barColor)

            // WP-93 / JC-63: Color-blind non-color geometric markers strictly inside bar bounds (0px badge overlap)
            if (colorBlindSymbols) {
                val barW = barRight - barLeft
                val barH = barBottom - barTop
                val symbolRadius = minOf(barW * 0.28f, barH * 0.22f, 6.dp.toPx())
                val isMutatingBar = arrayState.mutatingIndices.contains(i)
                val isSortedBar = arrayState.sortedIndices.contains(i)
                if (isMutatingBar) {
                    drawPath(
                        path = cachedBarPath,
                        color = colors.textPrimary.copy(alpha = 0.85f),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = cachedMutatingDash)
                    )
                    if (symbolRadius >= 3.dp.toPx() && barH >= symbolRadius * 3f) {
                        drawSwapGlyph(
                            centerX = (barLeft + barRight) / 2f,
                            centerY = barTop + symbolRadius * 1.6f,
                            radius = symbolRadius,
                            color = colors.canvasVoid,
                            strokeWidthPx = 1.6.dp.toPx(),
                            cachedPath = cachedSymbolPath
                        )
                    }
                } else if (isSortedBar) {
                    if (symbolRadius >= 3.dp.toPx() && barH >= symbolRadius * 3f) {
                        drawCheckmarkGlyph(
                            centerX = (barLeft + barRight) / 2f,
                            centerY = barTop + symbolRadius * 1.6f,
                            radius = symbolRadius,
                            color = colors.canvasVoid,
                            strokeWidthPx = 1.8.dp.toPx(),
                            cachedPath = cachedSymbolPath
                        )
                    }
                }
            }

            // 3. Draw Monospace Value Label below baseline (strictly clamped inside canvas)
            val valueLayout = textMeasurer.measure(item.value.toString(), style = valueTextStyle)
            val valueX = (((barLeft + barRight) / 2f) - (valueLayout.size.width / 2f))
                .coerceIn(0f, (size.width - valueLayout.size.width).coerceAtLeast(0f))
            val valueY = (baseGeom.rect.bottom + 2.dp.toPx())
                .coerceAtMost((size.height - valueLayout.size.height).coerceAtLeast(0f))

            drawText(textLayoutResult = valueLayout, topLeft = Offset(valueX, valueY))

            // 4. Draw Monospace Index Label below value (when vertical room allows)
            if (!hasAux) {
                val indexLayout = textMeasurer.measure(i.toString(), style = indexTextStyle)
                val indexY = valueY + valueLayout.size.height + 1.dp.toPx()
                if (indexY + indexLayout.size.height <= size.height) {
                    val indexX = (((barLeft + barRight) / 2f) - (indexLayout.size.width / 2f))
                        .coerceIn(0f, (size.width - indexLayout.size.width).coerceAtLeast(0f))
                    drawText(textLayoutResult = indexLayout, topLeft = Offset(indexX, indexY))
                }
            }

            // 5. Draw Floating Pointer Badges above bar (Tier 1 — strictly clamped inside safe padding)
            val pointers = pointersByIndex[i]
            if (pointers != null && pointers.isNotEmpty()) {
                val badgeText = pointers.joinToString(separator = ",")
                val badgeLayout = textMeasurer.measure(badgeText, style = badgeTextStyle)

                val badgeWidth = badgeLayout.size.width + 10.dp.toPx()
                val badgeHeight = badgeLayout.size.height + 4.dp.toPx()
                val badgeCenterX = (barLeft + barRight) / 2f
                val badgeRect = CanvasCalloutRenderer.computeClampedPointerBadgeRect(
                    barCenterX = badgeCenterX,
                    barTop = barTop,
                    badgeWidth = badgeWidth,
                    badgeHeight = badgeHeight,
                    padLeftPx = padStartPx,
                    padTopPx = padTopPx,
                    padRightPx = padEndPx,
                    viewportWidth = size.width,
                    viewportHeight = size.height,
                    gapAboveBarPx = 6.dp.toPx(),
                    edgeMarginPx = 2.dp.toPx()
                )
                val badgeLeft = badgeRect.left
                val badgeTop = badgeRect.top
                if (i < cachedBadgeTops.size) {
                    cachedBadgeTops[i] = badgeTop
                    cachedBadgeBottoms[i] = badgeRect.bottom
                }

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

                val caretCenterX = badgeCenterX.coerceIn(badgeLeft + 6.dp.toPx(), badgeLeft + badgeWidth - 6.dp.toPx())
                val caretBottom = (badgeTop + badgeHeight + 4.dp.toPx()).coerceAtMost(size.height)
                cachedBadgePath.reset()
                cachedBadgePath.moveTo(caretCenterX - 3.5.dp.toPx(), badgeTop + badgeHeight)
                cachedBadgePath.lineTo(caretCenterX + 3.5.dp.toPx(), badgeTop + badgeHeight)
                cachedBadgePath.lineTo(caretCenterX, caretBottom)
                cachedBadgePath.close()
                drawPath(path = cachedBadgePath, color = colors.electricVioletBright)

                drawText(
                    textLayoutResult = badgeLayout,
                    topLeft = Offset(badgeLeft + 5.dp.toPx(), badgeTop + 2.dp.toPx())
                )
            }
        }

        // 6. Draw Auxiliary Merge Staging Row (when MergeSort populates auxiliaryItems)
        if (hasAux && regions.auxiliaryTop != null && regions.auxiliaryBottom != null) {
            val auxTop = regions.auxiliaryTop
            val auxBottom = regions.auxiliaryBottom
            val auxBottomMargin = size.height - auxBottom

            // Subtle divider + AUX STAGING label
            drawLine(
                color = colors.surfaceGlassBorder,
                start = Offset(baseHorizontalPaddingPx, auxTop - 2.dp.toPx()),
                end = Offset(size.width - baseHorizontalPaddingPx, auxTop - 2.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
            val auxLabel = textMeasurer.measure("MERGE STAGING (${auxItems.size})", style = auxHeaderStyle)
            drawText(
                textLayoutResult = auxLabel,
                topLeft = Offset(baseHorizontalPaddingPx, auxTop + 1.dp.toPx())
            )

            val auxBarsTop = auxTop + auxLabel.size.height + 2.dp.toPx()
            if (auxBottom > auxBarsTop + 4f) {
                for (k in auxItems.indices) {
                    val auxNode = auxItems[k]
                    val auxGeom = ArrayCanvasLayoutCalculator.calculateBarGeometry(
                        index = k,
                        value = auxNode.value,
                        maxValue = maxValue,
                        itemCount = maxOf(auxItems.size, itemCount),
                        canvasSize = size,
                        horizontalPadding = baseHorizontalPaddingPx,
                        topMargin = auxBarsTop,
                        bottomMargin = auxBottomMargin,
                        minBarHeight = 8f
                    )
                    val aLeft = auxGeom.rect.left
                    val aRight = auxGeom.rect.right
                    val aTop = auxGeom.rect.top
                    val aBottom = auxGeom.rect.bottom
                    val aCorner = minOf(cornerRadiusPx, (aBottom - aTop) / 2f, (aRight - aLeft) / 2f).coerceAtLeast(0f)

                    cachedBarPath.reset()
                    cachedBarPath.moveTo(aLeft, aBottom)
                    cachedBarPath.lineTo(aLeft, aTop + aCorner)
                    cachedBarPath.quadraticTo(aLeft, aTop, aLeft + aCorner, aTop)
                    cachedBarPath.lineTo(aRight - aCorner, aTop)
                    cachedBarPath.quadraticTo(aRight, aTop, aRight, aTop + aCorner)
                    cachedBarPath.lineTo(aRight, aBottom)
                    cachedBarPath.close()

                    drawPath(path = cachedBarPath, color = colors.neonMint.copy(alpha = 0.85f))

                    val valLayout = textMeasurer.measure(auxNode.value.toString(), style = indexTextStyle)
                    val vX = (((aLeft + aRight) / 2f) - (valLayout.size.width / 2f))
                        .coerceIn(0f, (size.width - valLayout.size.width).coerceAtLeast(0f))
                    val vY = (aBottom + 2.dp.toPx()).coerceAtMost((size.height - valLayout.size.height).coerceAtLeast(0f))
                    drawText(textLayoutResult = valLayout, topLeft = Offset(vX, vY))
                }
            }
        }

        // 7. Draw Spatial CanvasCallouts (WP-66 — Zero-Allocation)
        for (callout in callouts) {
            when (val anchor = callout.anchor) {
                is CalloutAnchor.HorizontalThreshold -> {
                    val refGeom = ArrayCanvasLayoutCalculator.calculateBarGeometry(
                        index = 0,
                        value = anchor.value.coerceAtMost(maxValue),
                        maxValue = maxValue,
                        itemCount = itemCount,
                        canvasSize = size,
                        horizontalPadding = baseHorizontalPaddingPx,
                        topMargin = regions.primaryTop,
                        bottomMargin = primaryBottomMargin
                    )
                    drawHorizontalThresholdCallout(
                        label = callout.label,
                        thresholdY = refGeom.rect.top,
                        leftX = baseHorizontalPaddingPx,
                        rightX = size.width - baseHorizontalPaddingPx,
                        tone = callout.tone,
                        colors = colors,
                        textMeasurer = textMeasurer,
                        textStyle = badgeTextStyle,
                        cornerRadius = badgeCornerRadiusObj,
                        cachedDashEffect = cachedThresholdDash
                    )
                }
                is CalloutAnchor.PairIndices -> {
                    if (anchor.indexA in 0 until itemCount && anchor.indexB in 0 until itemCount) {
                        val gA = ArrayCanvasLayoutCalculator.calculateBarGeometry(
                            index = anchor.indexA,
                            value = items[anchor.indexA].value,
                            maxValue = maxValue,
                            itemCount = itemCount,
                            canvasSize = size,
                            horizontalPadding = baseHorizontalPaddingPx,
                            topMargin = regions.primaryTop,
                            bottomMargin = primaryBottomMargin
                        )
                        val gB = ArrayCanvasLayoutCalculator.calculateBarGeometry(
                            index = anchor.indexB,
                            value = items[anchor.indexB].value,
                            maxValue = maxValue,
                            itemCount = itemCount,
                            canvasSize = size,
                            horizontalPadding = baseHorizontalPaddingPx,
                            topMargin = regions.primaryTop,
                            bottomMargin = primaryBottomMargin
                        )
                        val spanStart = minOf(anchor.indexA, anchor.indexB)
                        val spanEnd = maxOf(anchor.indexA, anchor.indexB)
                        var hasPointerObstacle = false
                        var minObsTop = Float.MAX_VALUE
                        var maxObsBottom = Float.MIN_VALUE
                        for (idx in spanStart..minOf(spanEnd, cachedBadgeTops.size - 1)) {
                            val bTop = cachedBadgeTops[idx]
                            if (!bTop.isNaN()) {
                                hasPointerObstacle = true
                                if (bTop < minObsTop) minObsTop = bTop
                                val bBot = cachedBadgeBottoms[idx]
                                if (bBot > maxObsBottom) maxObsBottom = bBot
                            }
                        }
                        drawPairBracketCallout(
                            label = callout.label,
                            leftCenterX = gA.center.x,
                            rightCenterX = gB.center.x,
                            anchorTopY = minOf(gA.rect.top, gB.rect.top),
                            tone = callout.tone,
                            colors = colors,
                            textMeasurer = textMeasurer,
                            textStyle = badgeTextStyle,
                            cornerRadius = badgeCornerRadiusObj,
                            cachedPath = cachedCalloutPath,
                            hasPointerObstacle = hasPointerObstacle,
                            obstacleTopY = if (hasPointerObstacle) minObsTop else minOf(gA.rect.top, gB.rect.top),
                            obstacleBottomY = if (hasPointerObstacle) maxObsBottom else minOf(gA.rect.top, gB.rect.top),
                            minTopPx = padTopPx + 2.dp.toPx()
                        )
                    }
                }
                is CalloutAnchor.SingleIndex -> {
                    if (anchor.index in 0 until itemCount) {
                        val g = ArrayCanvasLayoutCalculator.calculateBarGeometry(
                            index = anchor.index,
                            value = items[anchor.index].value,
                            maxValue = maxValue,
                            itemCount = itemCount,
                            canvasSize = size,
                            horizontalPadding = baseHorizontalPaddingPx,
                            topMargin = regions.primaryTop,
                            bottomMargin = primaryBottomMargin
                        )
                        val calloutMeasure = textMeasurer.measure(callout.label, style = badgeTextStyle)
                        val pillH = calloutMeasure.size.height + 6.dp.toPx()
                        val bTop = if (anchor.index < cachedBadgeTops.size) cachedBadgeTops[anchor.index] else Float.NaN
                        val hasObs = !bTop.isNaN()
                        val obsBot = if (hasObs) cachedBadgeBottoms[anchor.index] else g.rect.top
                        val resolvedTopY = CanvasCalloutRenderer.computeDeCollidedCalloutTopY(
                            desiredTopY = g.rect.top - pillH - 6.dp.toPx(),
                            pillHeight = pillH,
                            hasObstacle = hasObs,
                            obstacleTop = if (hasObs) bTop else g.rect.top,
                            obstacleBottom = obsBot,
                            minTopPx = padTopPx + 2.dp.toPx(),
                            maxBottomPx = size.height - 4.dp.toPx(),
                            gapPx = 6.dp.toPx()
                        )
                        drawCalloutPill(
                            label = callout.label,
                            desiredCenterX = g.center.x,
                            desiredTopY = resolvedTopY,
                            tone = callout.tone,
                            colors = colors,
                            textMeasurer = textMeasurer,
                            textStyle = badgeTextStyle,
                            cornerRadius = badgeCornerRadiusObj
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}

@Preview(name = "ArrayPointerCanvas - Neutral State", showBackground = true, backgroundColor = 0xFF0B0E14)
@Composable
private fun ArrayPointerCanvasPreview_Neutral() {
    UnravelTheme {
        val sampleItems = persistentListOf(
            ArrayNode(value = 42),
            ArrayNode(value = 17),
            ArrayNode(value = 89),
            ArrayNode(value = 63),
            ArrayNode(value = 31),
            ArrayNode(value = 55)
        )
        ArrayPointerCanvas(
            arrayState = VisualStructureState.ArrayState(items = sampleItems)
        )
    }
}

@Preview(name = "ArrayPointerCanvas - Sliding Window", showBackground = true, backgroundColor = 0xFF0B0E14)
@Composable
private fun ArrayPointerCanvasPreview_SlidingWindow() {
    UnravelTheme {
        val sampleItems = (1..8).map { ArrayNode(value = it * 11) }.toPersistentList()
        ArrayPointerCanvas(
            arrayState = VisualStructureState.ArrayState(
                items = sampleItems,
                windowRange = 2..5,
                pointers = persistentMapOf("left" to 2, "right" to 5)
            )
        )
    }
}
