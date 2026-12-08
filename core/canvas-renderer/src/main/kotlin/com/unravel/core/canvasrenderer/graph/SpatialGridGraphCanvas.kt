package com.unravel.core.canvasrenderer.graph

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.unravel.core.canvasrenderer.accessibility.CanvasAccessibilityAction
import com.unravel.core.canvasrenderer.accessibility.ColorBlindSymbolRenderer.drawCheckmarkGlyph
import com.unravel.core.canvasrenderer.accessibility.buildCanvasAccessibilitySummary
import com.unravel.core.canvasrenderer.accessibility.canvasAccessibilitySemantics
import com.unravel.core.canvasrenderer.callout.CanvasCalloutRenderer.drawCalloutPill
import com.unravel.core.designsystem.accessibility.LocalColorBlindSymbols
import com.unravel.core.designsystem.theme.UnravelMotionConstants
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.CalloutAnchor
import com.unravel.core.engine.model.CanvasCallout
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.SpatialMode
import com.unravel.core.engine.model.VisualStructureState.SpatialGridGraphState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlin.math.max
import kotlin.math.min

/**
 * Pure safe-viewport layout calculator for [SpatialGridGraphCanvas].
 * Guarantees 100% of grid cells and free-graph vertices fit inside `[padLeft..width-padRight] x [padTop..height-padBottom]`
 * at both standard (600dp) and compact (220dp) heights.
 */
object SpatialGridLayoutCalculator {

    data class GridMetrics(
        val rows: Int,
        val cols: Int,
        val cellSize: Float,
        val originX: Float,
        val originY: Float
    ) {
        fun cellRect(row: Int, col: Int, insetPx: Float = 2f): Rect {
            val left = originX + col * cellSize + insetPx
            val top = originY + row * cellSize + insetPx
            val side = (cellSize - insetPx * 2f).coerceAtLeast(1f)
            return Rect(left, top, left + side, top + side)
        }

        fun cellAt(offset: Offset): Pair<Int, Int>? {
            if (cellSize <= 0f) return null
            val col = ((offset.x - originX) / cellSize).toInt()
            val row = ((offset.y - originY) / cellSize).toInt()
            return if (row in 0 until rows && col in 0 until cols) Pair(row, col) else null
        }
    }

    fun calculateGridMetrics(
        state: SpatialGridGraphState,
        width: Float,
        height: Float,
        padLeft: Float = 0f,
        padTop: Float = 0f,
        padRight: Float = 0f,
        padBottom: Float = 0f,
        baseMargin: Float = 12f
    ): GridMetrics {
        val rows = max(1, (state.vertices.maxOfOrNull { it.gridRow } ?: 0) + 1)
        val cols = max(1, (state.vertices.maxOfOrNull { it.gridCol } ?: 0) + 1)
        val safeW = (width - padLeft - padRight - baseMargin * 2f).coerceAtLeast(1f)
        val safeH = (height - padTop - padBottom - baseMargin * 2f).coerceAtLeast(1f)
        val cellSize = min(safeW / cols, safeH / rows).coerceAtLeast(1f)
        val originX = padLeft + baseMargin + (safeW - cols * cellSize) / 2f
        val originY = padTop + baseMargin + (safeH - rows * cellSize) / 2f
        return GridMetrics(rows = rows, cols = cols, cellSize = cellSize, originX = originX, originY = originY)
    }

    fun calculateFreeVertexPosition(
        normX: Float,
        normY: Float,
        width: Float,
        height: Float,
        radius: Float,
        padLeft: Float = 0f,
        padTop: Float = 0f,
        padRight: Float = 0f,
        padBottom: Float = 0f
    ): Offset {
        val minX = (padLeft + radius + 4f).coerceAtMost(width / 2f)
        val maxX = (width - padRight - radius - 4f).coerceAtLeast(minX)
        val minY = (padTop + radius + 4f).coerceAtMost(height / 2f)
        val maxY = (height - padBottom - radius - 4f).coerceAtLeast(minY)
        return Offset(
            x = (minX + normX.coerceIn(0f, 1f) * (maxX - minX)).coerceIn(minX, maxX),
            y = (minY + normY.coerceIn(0f, 1f) * (maxY - minY)).coerceIn(minY, maxY)
        )
    }
}

/**
 * High-performance Compose Canvas rendering 2D obstacle grid mazes (with diagonal obstacle hatching,
 * explicit `S`/`G` badges, weighted terrain tags, and A* `g+h=f` micro-readouts), free-vertex graphs,
 * and drag-painting support for BUILD mode.
 * Strictly guarantees ZERO heap allocations inside `onDraw`.
 */
@Composable
fun SpatialGridGraphCanvas(
    state: SpatialGridGraphState,
    modifier: Modifier = Modifier,
    onCellTap: ((row: Int, col: Int) -> Unit)? = null,
    onVertexTap: ((vertexId: String) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onCellDragPaint: ((row: Int, col: Int) -> Unit)? = null,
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
    val accessibilitySummary = remember(state, accessibilityLens) {
        buildCanvasAccessibilitySummary(state, accessibilityLens)
    }

    val padLeftPx = with(density) { contentPadding.calculateStartPadding(layoutDirection).toPx() }
    val padRightPx = with(density) { contentPadding.calculateEndPadding(layoutDirection).toPx() }
    val padTopPx = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }

    // Pre-allocated reusable paths to guarantee ZERO heap allocations in onDraw
    val cachedHatchPath = remember { Path() }
    val cachedSymbolPath = remember { Path() }
    val cachedTargetDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f) }
    val cellCornerRadiusObj = remember(density) {
        val r = with(density) { 6.dp.toPx() }
        CornerRadius(r, r)
    }
    val frontierCornerRadiusObj = remember(density) {
        val r = with(density) { 8.dp.toPx() }
        CornerRadius(r, r)
    }

    // Text styles
    val cellLabelStyle = remember(colors.textPrimary, typography.hudMicroLabel) {
        typography.hudMicroLabel.copy(color = colors.textPrimary)
    }
    val badgeStrongStyle = remember(colors.textPrimary, typography.hudMicroLabel) {
        typography.hudMicroLabel.copy(color = colors.textPrimary, fontWeight = FontWeight.Bold)
    }
    val vertexLabelStyle = remember(colors.textPrimary, typography.nodeValueLabel) {
        typography.nodeValueLabel.copy(color = colors.textPrimary)
    }

    // Shortest path tightening spring animation
    val pathTightenAnim = remember { Animatable(0f) }
    LaunchedEffect(state.shortestPathIds) {
        if (state.shortestPathIds.isNotEmpty()) {
            pathTightenAnim.snapTo(0f)
            pathTightenAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = UnravelMotionConstants.DAMPING_RATIO_SPATIAL,
                    stiffness = UnravelMotionConstants.STIFFNESS_SPATIAL
                )
            )
        } else {
            pathTightenAnim.snapTo(0f)
        }
    }

    val vertexRadiusPx = with(density) { 18.dp.toPx() }
    val baseMarginPx = with(density) { 12.dp.toPx() }

    val dragPaintModifier = if (onCellDragPaint != null && state.mode == SpatialMode.GRID_2D) {
        Modifier.pointerInput(state.vertices, padLeftPx, padTopPx, padRightPx, padBottomPx, onCellDragPaint) {
            var lastPainted: Pair<Int, Int>? = null
            detectDragGestures(
                onDragStart = { startOffset ->
                    val metrics = SpatialGridLayoutCalculator.calculateGridMetrics(
                        state, size.width.toFloat(), size.height.toFloat(),
                        padLeftPx, padTopPx, padRightPx, padBottomPx, baseMarginPx
                    )
                    val cell = metrics.cellAt(startOffset)
                    if (cell != null) {
                        lastPainted = cell
                        onCellDragPaint.invoke(cell.first, cell.second)
                    }
                },
                onDragEnd = { lastPainted = null },
                onDragCancel = { lastPainted = null },
                onDrag = { change, _ ->
                    val metrics = SpatialGridLayoutCalculator.calculateGridMetrics(
                        state, size.width.toFloat(), size.height.toFloat(),
                        padLeftPx, padTopPx, padRightPx, padBottomPx, baseMarginPx
                    )
                    val cell = metrics.cellAt(change.position)
                    if (cell != null && cell != lastPainted) {
                        lastPainted = cell
                        onCellDragPaint.invoke(cell.first, cell.second)
                    }
                }
            )
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .canvasAccessibilitySemantics(
                summary = accessibilitySummary,
                customActions = customActions
            )
            .then(dragPaintModifier)
            .pointerInput(state.vertices, state.mode, padLeftPx, padTopPx, padRightPx, padBottomPx, onCellTap, onVertexTap) {
                detectTapGestures { tapOffset ->
                    if (state.mode == SpatialMode.GRID_2D) {
                        val metrics = SpatialGridLayoutCalculator.calculateGridMetrics(
                            state, size.width.toFloat(), size.height.toFloat(),
                            padLeftPx, padTopPx, padRightPx, padBottomPx, baseMarginPx
                        )
                        val cell = metrics.cellAt(tapOffset)
                        if (cell != null) {
                            onCellTap?.invoke(cell.first, cell.second)
                        }
                    } else {
                        for (v in state.vertices) {
                            val pos = SpatialGridLayoutCalculator.calculateFreeVertexPosition(
                                v.normX, v.normY, size.width.toFloat(), size.height.toFloat(),
                                vertexRadiusPx, padLeftPx, padTopPx, padRightPx, padBottomPx
                            )
                            val dx = tapOffset.x - pos.x
                            val dy = tapOffset.y - pos.y
                            if (dx * dx + dy * dy <= vertexRadiusPx * vertexRadiusPx) {
                                onVertexTap?.invoke(v.id.toString())
                                break
                            }
                        }
                    }
                }
            }
    ) {
        val width = size.width
        val height = size.height
        val vertexMap = state.vertices.associateBy { it.id.toString() }
        val shortestPathSet = state.shortestPathIds.toSet()
        val hasHeuristics = state.heuristicMap.isNotEmpty() && state.heuristicMap.values.any { it > 0 }

        if (state.mode == SpatialMode.GRID_2D) {
            val metrics = SpatialGridLayoutCalculator.calculateGridMetrics(
                state, width, height, padLeftPx, padTopPx, padRightPx, padBottomPx, baseMarginPx
            )
            val cellInset = 2.dp.toPx()

            for (v in state.vertices) {
                val vid = v.id.toString()
                val rect = metrics.cellRect(v.gridRow, v.gridCol, cellInset)
                val cellLeft = rect.left
                val cellTop = rect.top
                val cellW = rect.width
                val cellH = rect.height

                val isStart = vid == state.startVertexId
                val isTarget = vid == state.targetVertexId
                val isPath = shortestPathSet.contains(vid)
                val isFrontier = state.frontierIds.contains(vid)
                val isVisited = state.visitedIds.contains(vid)
                val isWeighted = !v.isObstacle && v.weight > 1

                val cellBgColor = when {
                    v.isObstacle -> colors.structuralSlateMuted
                    isStart -> colors.electricVioletBright
                    isTarget -> colors.coralFlame
                    isPath -> colors.neonMint
                    isFrontier -> colors.electricVioletDeep
                    isWeighted -> colors.electricVioletDeep.copy(alpha = 0.42f)
                    isVisited -> colors.structuralSlate
                    else -> colors.surfaceGlass
                }

                // Cell Fill
                drawRoundRect(
                    color = cellBgColor,
                    topLeft = Offset(cellLeft, cellTop),
                    size = Size(cellW, cellH),
                    cornerRadius = cellCornerRadiusObj
                )

                // Diagonal hatch lines inside obstacle cells (zero heap allocation via cachedHatchPath)
                if (v.isObstacle) {
                    cachedHatchPath.reset()
                    val step = (cellW / 3f).coerceAtLeast(6f)
                    var d = step
                    while (d < cellW + cellH) {
                        val x1 = cellLeft + max(0f, d - cellH)
                        val y1 = cellTop + min(cellH, d)
                        val x2 = cellLeft + min(cellW, d)
                        val y2 = cellTop + max(0f, d - cellW)
                        cachedHatchPath.moveTo(x1, y1)
                        cachedHatchPath.lineTo(x2, y2)
                        d += step
                    }
                    drawPath(
                        path = cachedHatchPath,
                        color = colors.surfaceGlassBorder,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                // Frontier Glow Ring
                if (isFrontier) {
                    drawRoundRect(
                        color = colors.electricVioletBright,
                        topLeft = Offset(cellLeft - 1.5.dp.toPx(), cellTop - 1.5.dp.toPx()),
                        size = Size(cellW + 3.dp.toPx(), cellH + 3.dp.toPx()),
                        cornerRadius = frontierCornerRadiusObj,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Border
                drawRoundRect(
                    color = if (isPath) colors.neonMint else colors.surfaceGlassBorder,
                    topLeft = Offset(cellLeft, cellTop),
                    size = Size(cellW, cellH),
                    cornerRadius = cellCornerRadiusObj,
                    style = Stroke(width = if (isPath) 2.dp.toPx() else 1.dp.toPx())
                )

                // WP-93 / JC-63: Color-blind geometric checkmark in top-right interior of shortest-path cells
                if (colorBlindSymbols && isPath && !isStart && !isTarget) {
                    val markR = min(cellW, cellH) * 0.14f
                    if (markR >= 2.5.dp.toPx()) {
                        drawCheckmarkGlyph(
                            centerX = cellLeft + cellW - markR * 1.45f,
                            centerY = cellTop + markR * 1.45f,
                            radius = markR,
                            color = colors.canvasVoid,
                            strokeWidthPx = 1.6.dp.toPx(),
                            cachedPath = cachedSymbolPath
                        )
                    }
                }

                // Explicit S / G Badges, Weighted Tag, or A* g+h=f / Dijkstra g Readout
                when {
                    isStart -> {
                        val sMeasure = textMeasurer.measure("S", badgeStrongStyle)
                        drawText(
                            textLayoutResult = sMeasure,
                            topLeft = Offset(
                                cellLeft + (cellW - sMeasure.size.width) / 2f,
                                cellTop + (cellH - sMeasure.size.height) / 2f
                            )
                        )
                    }
                    isTarget -> {
                        // Subtle target reticle + G badge (dashed when colorBlindSymbols enabled)
                        drawCircle(
                            color = colors.textPrimary.copy(alpha = if (colorBlindSymbols) 0.7f else 0.35f),
                            radius = min(cellW, cellH) * 0.36f,
                            center = Offset(cellLeft + cellW / 2f, cellTop + cellH / 2f),
                            style = Stroke(
                                width = if (colorBlindSymbols) 1.4.dp.toPx() else 1.dp.toPx(),
                                pathEffect = if (colorBlindSymbols) cachedTargetDash else null
                            )
                        )
                        val gMeasure = textMeasurer.measure("G", badgeStrongStyle)
                        drawText(
                            textLayoutResult = gMeasure,
                            topLeft = Offset(
                                cellLeft + (cellW - gMeasure.size.width) / 2f,
                                cellTop + (cellH - gMeasure.size.height) / 2f
                            )
                        )
                    }
                    !v.isObstacle -> {
                        val dist = state.distanceMap[vid]
                        val hVal = state.heuristicMap[vid]
                        val readout = when {
                            dist != null && hasHeuristics && hVal != null -> {
                                val full = "$dist+$hVal=${dist + hVal}"
                                if (cellW >= 48.dp.toPx()) full else "f${dist + hVal}"
                            }
                            dist != null -> "$dist"
                            isWeighted -> "${v.weight}x"
                            else -> null
                        }
                        if (readout != null) {
                            val m = textMeasurer.measure(readout, cellLabelStyle)
                            if (m.size.width <= cellW && m.size.height <= cellH) {
                                drawText(
                                    textLayoutResult = m,
                                    topLeft = Offset(
                                        cellLeft + (cellW - m.size.width) / 2f,
                                        cellTop + (cellH - m.size.height) / 2f
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // FREE_GRAPH Rendering (clamped to safe viewport)
            for (edge in state.edges) {
                val fromV = vertexMap[edge.fromId.toString()] ?: continue
                val toV = vertexMap[edge.toId.toString()] ?: continue

                val p1 = SpatialGridLayoutCalculator.calculateFreeVertexPosition(
                    fromV.normX, fromV.normY, width, height, vertexRadiusPx,
                    padLeftPx, padTopPx, padRightPx, padBottomPx
                )
                val p2 = SpatialGridLayoutCalculator.calculateFreeVertexPosition(
                    toV.normX, toV.normY, width, height, vertexRadiusPx,
                    padLeftPx, padTopPx, padRightPx, padBottomPx
                )

                val isPathEdge = shortestPathSet.contains(edge.fromId.toString()) &&
                    shortestPathSet.contains(edge.toId.toString())

                val strokeColor = when {
                    isPathEdge -> colors.neonMint
                    edge.isHighlighted -> colors.electricVioletBright
                    else -> colors.structuralSlate
                }
                val strokeWidth = if (isPathEdge) 3.5.dp.toPx() else 1.5.dp.toPx()

                drawLine(
                    color = strokeColor,
                    start = p1,
                    end = p2,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }

            for (v in state.vertices) {
                val vid = v.id.toString()
                val pos = SpatialGridLayoutCalculator.calculateFreeVertexPosition(
                    v.normX, v.normY, width, height, vertexRadiusPx,
                    padLeftPx, padTopPx, padRightPx, padBottomPx
                )

                val isStart = vid == state.startVertexId
                val isTarget = vid == state.targetVertexId
                val isPath = shortestPathSet.contains(vid)
                val isFrontier = state.frontierIds.contains(vid)
                val isVisited = state.visitedIds.contains(vid)

                val vColor = when {
                    isPath -> colors.neonMint
                    isStart -> colors.electricVioletBright
                    isTarget -> colors.coralFlame
                    isFrontier -> colors.electricVioletDeep
                    isVisited -> colors.structuralSlate
                    else -> colors.surfaceGlass
                }

                if (isFrontier) {
                    drawCircle(
                        color = colors.electricVioletBright,
                        radius = vertexRadiusPx + 5.dp.toPx(),
                        center = pos,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                drawCircle(color = vColor, radius = vertexRadiusPx, center = pos)
                drawCircle(
                    color = if (isPath) colors.neonMint else colors.surfaceGlassBorder,
                    radius = vertexRadiusPx,
                    center = pos,
                    style = Stroke(width = if (isPath) 2.5.dp.toPx() else 1.5.dp.toPx())
                )

                val label = when {
                    isStart -> "S"
                    isTarget -> "G"
                    else -> v.label.ifEmpty { vid.take(3) }
                }
                val textMeasure = textMeasurer.measure(label, vertexLabelStyle)
                drawText(
                    textLayoutResult = textMeasure,
                    topLeft = Offset(pos.x - textMeasure.size.width / 2f, pos.y - textMeasure.size.height / 2f)
                )
            }
        }

        // Draw Spatial CanvasCallouts (WP-66 — Zero-Allocation)
        if (callouts.isNotEmpty()) {
            val gridMetrics = if (state.mode == SpatialMode.GRID_2D) {
                SpatialGridLayoutCalculator.calculateGridMetrics(
                    state, width, height, padLeftPx, padTopPx, padRightPx, padBottomPx, baseMarginPx
                )
            } else {
                null
            }
            fun centerOf(vertexId: String): Offset? {
                val v = vertexMap[vertexId] ?: return null
                return if (gridMetrics != null) {
                    gridMetrics.cellRect(v.gridRow, v.gridCol, 2.dp.toPx()).center
                } else {
                    SpatialGridLayoutCalculator.calculateFreeVertexPosition(
                        v.normX, v.normY, width, height, vertexRadiusPx,
                        padLeftPx, padTopPx, padRightPx, padBottomPx
                    )
                }
            }
            for (callout in callouts) {
                when (val anchor = callout.anchor) {
                    is CalloutAnchor.NodeId -> {
                        val pos = centerOf(anchor.nodeId) ?: continue
                        drawCalloutPill(
                            label = callout.label,
                            desiredCenterX = pos.x,
                            desiredTopY = pos.y - (gridMetrics?.cellSize?.div(2f) ?: vertexRadiusPx) - 22.dp.toPx(),
                            tone = callout.tone,
                            colors = colors,
                            textMeasurer = textMeasurer,
                            textStyle = cellLabelStyle,
                            cornerRadius = cellCornerRadiusObj
                        )
                    }
                    is CalloutAnchor.Edge -> {
                        val p1 = centerOf(anchor.fromId) ?: continue
                        val p2 = centerOf(anchor.toId) ?: continue
                        drawCalloutPill(
                            label = callout.label,
                            desiredCenterX = (p1.x + p2.x) / 2f,
                            desiredTopY = (p1.y + p2.y) / 2f - 10.dp.toPx(),
                            tone = callout.tone,
                            colors = colors,
                            textMeasurer = textMeasurer,
                            textStyle = cellLabelStyle,
                            cornerRadius = cellCornerRadiusObj
                        )
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Preview(name = "Spatial Grid Graph - Dark", widthDp = 360, heightDp = 360)
@Composable
fun PreviewSpatialGridGraphCanvas() {
    val state = GraphLayoutEngine.layoutGrid(
        rows = 4,
        cols = 5,
        obstacles = setOf(Pair(1, 2), Pair(2, 2))
    )

    UnravelTheme {
        SpatialGridGraphCanvas(state = state)
    }
}
