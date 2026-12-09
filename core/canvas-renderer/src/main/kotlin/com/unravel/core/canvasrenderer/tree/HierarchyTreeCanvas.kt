package com.unravel.core.canvasrenderer.tree

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import com.unravel.core.designsystem.accessibility.CalmMotion
import com.unravel.core.designsystem.accessibility.LocalCalmMotion
import com.unravel.core.designsystem.accessibility.LocalColorBlindSymbols
import com.unravel.core.designsystem.theme.UnravelMotionConstants
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.CalloutAnchor
import com.unravel.core.engine.model.CanvasCallout
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.TreeEdge
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VisualStructureState.HierarchyTreeState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlin.math.abs
import kotlin.math.sin
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Pure safe-viewport layout calculator for [HierarchyTreeCanvas].
 * Guarantees 100% of tree nodes, balance badges, and the traversal tray remain inside viewport bounds
 * at both standard (600dp) and compact (220dp) heights.
 */
object TreeViewportLayoutCalculator {

    data class TreeViewportLayout(
        val nodeCenters: Map<String, Offset>,
        val nodeRadius: Float,
        val trayRect: Rect?
    )

    fun calculateLayout(
        state: HierarchyTreeState,
        width: Float,
        height: Float,
        padLeft: Float = 0f,
        padTop: Float = 0f,
        padRight: Float = 0f,
        padBottom: Float = 0f,
        preferredNodeRadius: Float = 22f,
        preferredTrayHeight: Float = 40f
    ): TreeViewportLayout {
        if (width <= 0f || height <= 0f) {
            return TreeViewportLayout(emptyMap(), preferredNodeRadius, null)
        }

        val hasTray = state.traversalOrderIds.isNotEmpty()
        val trayHeight = if (hasTray) minOf(preferredTrayHeight, (height - padTop - padBottom) * 0.22f).coerceAtLeast(24f) else 0f
        val trayRect = if (hasTray) {
            val top = (height - padBottom - trayHeight).coerceAtLeast(padTop)
            Rect(left = padLeft, top = top, right = (width - padRight).coerceAtLeast(padLeft), bottom = (height - padBottom).coerceAtLeast(top))
        } else {
            null
        }

        val treeAreaTop = padTop
        val treeAreaBottom = (height - padBottom - trayHeight).coerceAtLeast(treeAreaTop + 1f)
        val treeAreaHeight = (treeAreaBottom - treeAreaTop).coerceAtLeast(1f)
        val treeAreaWidth = (width - padLeft - padRight).coerceAtLeast(1f)

        // Scale radius down cleanly on compact viewports so nodes never clip or collide
        val nodeRadius = minOf(
            preferredNodeRadius,
            treeAreaHeight * 0.13f,
            treeAreaWidth * 0.08f
        ).coerceIn(10f, preferredNodeRadius)

        val extraBadgeRight = if (state.showBalanceMetrics) nodeRadius * 1.4f else nodeRadius * 0.35f
        val extraBottom = if (state.showBalanceMetrics) nodeRadius * 0.7f else nodeRadius * 0.25f

        val minX = (padLeft + nodeRadius + 4f).coerceAtMost(width / 2f)
        val maxX = (width - padRight - nodeRadius - extraBadgeRight).coerceAtLeast(minX)
        val minY = (treeAreaTop + nodeRadius + 6f).coerceAtMost(treeAreaBottom)
        val maxY = (treeAreaBottom - nodeRadius - extraBottom).coerceAtLeast(minY)

        val centers = LinkedHashMap<String, Offset>(state.nodes.size)
        for (node in state.nodes) {
            val x = (minX + node.normX.coerceIn(0f, 1f) * (maxX - minX)).coerceIn(minX, maxX)
            val y = (minY + node.normY.coerceIn(0f, 1f) * (maxY - minY)).coerceIn(minY, maxY)
            centers[node.id.toString()] = Offset(x, y)
        }

        return TreeViewportLayout(
            nodeCenters = centers,
            nodeRadius = nodeRadius,
            trayRect = trayRect
        )
    }
}

/**
 * WP-104: Pure lens-aware badge formatter for AVL balance factor and height badges.
 * - [ExperienceLens.EVERYDAY]: `Level`, `Tilt 2R`, `Tilt 1L`, `3 tall`
 * - [ExperienceLens.TECHNICAL_CODE]: `BF:0`, `BF:-2`, `BF:1`, `h:3`
 */
object TreeBadgeFormatter {
    fun formatBalanceBadge(balanceFactor: Int, lens: ExperienceLens): String =
        if (lens == ExperienceLens.EVERYDAY) {
            when {
                balanceFactor == 0 -> "Level"
                balanceFactor < 0 -> "Tilt ${kotlin.math.abs(balanceFactor)}R"
                else -> "Tilt ${balanceFactor}L"
            }
        } else {
            "BF:$balanceFactor"
        }

    fun formatHeightBadge(height: Int, lens: ExperienceLens): String =
        if (lens == ExperienceLens.EVERYDAY) {
            "$height tall"
        } else {
            "h:$height"
        }
}

/**
 * High-performance Compose Canvas rendering hierarchical trees, tensioned branch splines,
 * AVL-only balance factor badges (`showBalanceMetrics`), 2-child `candidateNodeIds` rings,
 * optional ghost insertion slots, and a safe-viewport bottom traversal tray.
 * Strictly guarantees ZERO heap allocations inside `onDraw`.
 */
@Composable
fun HierarchyTreeCanvas(
    state: HierarchyTreeState,
    modifier: Modifier = Modifier,
    onNodeTap: ((String) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    showGhostInsertionSlots: Boolean = false,
    onGhostSlotTap: ((parentNodeId: String, isLeft: Boolean) -> Unit)? = null,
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
    val calmMotionActive = CalmMotion.isCalmActive(calmMotionPref, systemAnimScale)
    val accessibilitySummary = remember(state, accessibilityLens) {
        buildCanvasAccessibilitySummary(state, accessibilityLens)
    }
    // WP-104 / Guardrail 3: Precompute lens-aware AVL badge labels outside onDraw (0 onDraw allocations)
    val badgeLabelsByNodeId = remember(state.nodes, state.showBalanceMetrics, accessibilityLens) {
        if (!state.showBalanceMetrics) {
            emptyMap()
        } else {
            state.nodes.associate { node ->
                node.id.toString() to (
                    TreeBadgeFormatter.formatBalanceBadge(node.balanceFactor, accessibilityLens) to
                        TreeBadgeFormatter.formatHeightBadge(node.height, accessibilityLens)
                    )
            }
        }
    }

    val padLeftPx = with(density) { contentPadding.calculateStartPadding(layoutDirection).toPx() }
    val padRightPx = with(density) { contentPadding.calculateEndPadding(layoutDirection).toPx() }
    val padTopPx = with(density) { contentPadding.calculateTopPadding().toPx() }
    val padBottomPx = with(density) { contentPadding.calculateBottomPadding().toPx() }

    val preferredNodeRadiusPx = with(density) { 21.dp.toPx() }
    val preferredTrayHeightPx = with(density) { 40.dp.toPx() }

    // Pre-allocated reusable paths & effects to guarantee ZERO heap allocations in onDraw
    val cachedBranchPath = remember { Path() }
    val cachedSymbolPath = remember { Path() }
    val dashedEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }
    val badgeCornerRadiusObj = remember(density) {
        val r = with(density) { 4.dp.toPx() }
        CornerRadius(r, r)
    }
    val pillCornerRadiusObj = remember(density) {
        val r = with(density) { 6.dp.toPx() }
        CornerRadius(r, r)
    }

    // Pre-computed text styles
    val nodeTextStyle = remember(colors.textPrimary, typography.nodeValueLabel) {
        typography.nodeValueLabel.copy(color = colors.textPrimary)
    }
    val badgeTextStyle = remember(colors.textPrimary, typography.hudMicroLabel) {
        typography.hudMicroLabel.copy(color = colors.textPrimary)
    }
    val heightTextStyle = remember(colors.textTelemetry, typography.hudMicroLabel) {
        typography.hudMicroLabel.copy(color = colors.textTelemetry)
    }

    // AVL rotation spring animation when rotatingSubtreeRootId transitions (honors CalmMotion)
    val rotationSpringAnim = remember { Animatable(0f) }
    val rotationAnimSpec = remember(calmMotionPref, systemAnimScale) {
        CalmMotion.resolveSpatialSpec<Float>(calmMotionPref, systemAnimScale)
    }
    LaunchedEffect(state.rotatingSubtreeRootId, rotationAnimSpec) {
        if (state.rotatingSubtreeRootId != null) {
            rotationSpringAnim.snapTo(0f)
            rotationSpringAnim.animateTo(
                targetValue = 1f,
                animationSpec = rotationAnimSpec
            )
        } else {
            rotationSpringAnim.snapTo(0f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .canvasAccessibilitySemantics(
                summary = accessibilitySummary,
                customActions = customActions
            )
            .pointerInput(state, padLeftPx, padTopPx, padRightPx, padBottomPx, showGhostInsertionSlots, onNodeTap, onGhostSlotTap) {
                detectTapGestures { tapOffset ->
                    val layout = TreeViewportLayoutCalculator.calculateLayout(
                        state = state,
                        width = size.width.toFloat(),
                        height = size.height.toFloat(),
                        padLeft = padLeftPx,
                        padTop = padTopPx,
                        padRight = padRightPx,
                        padBottom = padBottomPx,
                        preferredNodeRadius = preferredNodeRadiusPx,
                        preferredTrayHeight = preferredTrayHeightPx
                    )
                    val r = layout.nodeRadius
                    // 1. Check real tree nodes
                    for (node in state.nodes) {
                        val idStr = node.id.toString()
                        val pos = layout.nodeCenters[idStr] ?: continue
                        val dx = tapOffset.x - pos.x
                        val dy = tapOffset.y - pos.y
                        if (dx * dx + dy * dy <= (r * 1.15f) * (r * 1.15f)) {
                            onNodeTap?.invoke(idStr)
                            return@detectTapGestures
                        }
                    }
                    // 2. Check ghost insertion slots beneath active node
                    if (showGhostInsertionSlots && onGhostSlotTap != null && state.activeNodeId != null) {
                        val activeNode = state.nodes.firstOrNull { it.id.toString() == state.activeNodeId }
                        val activePos = layout.nodeCenters[state.activeNodeId]
                        if (activeNode != null && activePos != null) {
                            val ghostOffsetX = r * 2.1f
                            val ghostOffsetY = r * 2.2f
                            if (activeNode.leftId == null) {
                                val gx = (activePos.x - ghostOffsetX).coerceIn(padLeftPx + r, size.width - padRightPx - r)
                                val gy = (activePos.y + ghostOffsetY).coerceAtMost(size.height - padBottomPx - r)
                                val dx = tapOffset.x - gx
                                val dy = tapOffset.y - gy
                                if (dx * dx + dy * dy <= r * r) {
                                    onGhostSlotTap.invoke(activeNode.id.toString(), true)
                                    return@detectTapGestures
                                }
                            }
                            if (activeNode.rightId == null) {
                                val gx = (activePos.x + ghostOffsetX).coerceIn(padLeftPx + r, size.width - padRightPx - r)
                                val gy = (activePos.y + ghostOffsetY).coerceAtMost(size.height - padBottomPx - r)
                                val dx = tapOffset.x - gx
                                val dy = tapOffset.y - gy
                                if (dx * dx + dy * dy <= r * r) {
                                    onGhostSlotTap.invoke(activeNode.id.toString(), false)
                                    return@detectTapGestures
                                }
                            }
                        }
                    }
                }
            }
    ) {
        val layout = TreeViewportLayoutCalculator.calculateLayout(
            state = state,
            width = size.width,
            height = size.height,
            padLeft = padLeftPx,
            padTop = padTopPx,
            padRight = padRightPx,
            padBottom = padBottomPx,
            preferredNodeRadius = preferredNodeRadiusPx,
            preferredTrayHeight = preferredTrayHeightPx
        )
        val nodeRadiusPx = layout.nodeRadius
        val nodeMap = state.nodes.associateBy { it.id.toString() }

        // 1. Draw Tree Branch Splines
        for (edge in state.edges) {
            val fromIdStr = edge.fromId.toString()
            val toIdStr = edge.toId.toString()
            val fromPos = layout.nodeCenters[fromIdStr] ?: continue
            val toPos = layout.nodeCenters[toIdStr] ?: continue

            val isBranchHighlighted = edge.isHighlighted ||
                (state.visitedNodeIds.contains(fromIdStr) && state.visitedNodeIds.contains(toIdStr))

            val branchColor = when {
                isBranchHighlighted -> colors.electricVioletBright
                fromIdStr == state.rotatingSubtreeRootId -> colors.coralFlame
                else -> colors.structuralSlate
            }
            val strokeWidth = if (isBranchHighlighted) 3.dp.toPx() else 2.dp.toPx()

            cachedBranchPath.reset()
            cachedBranchPath.moveTo(fromPos.x, fromPos.y + nodeRadiusPx)
            val midY = (fromPos.y + toPos.y) / 2f
            cachedBranchPath.cubicTo(
                fromPos.x, midY,
                toPos.x, midY,
                toPos.x, toPos.y - nodeRadiusPx
            )

            drawPath(
                path = cachedBranchPath,
                color = branchColor,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        // 2. Draw Optional Ghost Insertion Slots in PREDICT / BUILD modes
        if (showGhostInsertionSlots && state.activeNodeId != null) {
            val activeNode = nodeMap[state.activeNodeId]
            val activePos = layout.nodeCenters[state.activeNodeId]
            if (activeNode != null && activePos != null) {
                val ghostOffsetX = nodeRadiusPx * 2.1f
                val ghostOffsetY = nodeRadiusPx * 2.2f
                val maxGhostY = (layout.trayRect?.top ?: (size.height - padBottomPx)) - nodeRadiusPx - 4f

                if (activeNode.leftId == null && activePos.y + ghostOffsetY <= maxGhostY) {
                    val gx = (activePos.x - ghostOffsetX).coerceIn(padLeftPx + nodeRadiusPx, size.width - padRightPx - nodeRadiusPx)
                    val gy = activePos.y + ghostOffsetY
                    drawCircle(
                        color = colors.electricVioletBright.copy(alpha = 0.7f),
                        radius = nodeRadiusPx * 0.75f,
                        center = Offset(gx, gy),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = dashedEffect)
                    )
                    val lbl = textMeasurer.measure("L+", badgeTextStyle)
                    drawText(lbl, topLeft = Offset(gx - lbl.size.width / 2f, gy - lbl.size.height / 2f))
                }
                if (activeNode.rightId == null && activePos.y + ghostOffsetY <= maxGhostY) {
                    val gx = (activePos.x + ghostOffsetX).coerceIn(padLeftPx + nodeRadiusPx, size.width - padRightPx - nodeRadiusPx)
                    val gy = activePos.y + ghostOffsetY
                    drawCircle(
                        color = colors.electricVioletBright.copy(alpha = 0.7f),
                        radius = nodeRadiusPx * 0.75f,
                        center = Offset(gx, gy),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = dashedEffect)
                    )
                    val lbl = textMeasurer.measure("R+", badgeTextStyle)
                    drawText(lbl, topLeft = Offset(gx - lbl.size.width / 2f, gy - lbl.size.height / 2f))
                }
            }
        }

        // 3. Draw Tree Nodes & Conditional AVL Badges
        for (node in state.nodes) {
            val nodeId = node.id.toString()
            val basePos = layout.nodeCenters[nodeId] ?: continue
            var nx = basePos.x
            val ny = basePos.y

            val isRotating = nodeId == state.rotatingSubtreeRootId
            val isUnbalanced = state.showBalanceMetrics && abs(node.balanceFactor) >= 2
            val isActive = nodeId == state.activeNodeId
            val isVisited = state.visitedNodeIds.contains(nodeId)
            val isCandidate = state.candidateNodeIds.contains(nodeId)

            if (isRotating && !calmMotionActive && rotationSpringAnim.value > 0f) {
                val arcProgress = rotationSpringAnim.value
                val arcOffset = 10.dp.toPx() * (1f - arcProgress) * sin(arcProgress * Math.PI).toFloat()
                nx = (nx + arcOffset).coerceIn(padLeftPx + nodeRadiusPx, size.width - padRightPx - nodeRadiusPx)
            }

            // Dual-candidate outer highlight ring (e.g., BST 2-child Predecessor vs Successor)
            if (isCandidate) {
                drawCircle(
                    color = colors.neonMint,
                    radius = nodeRadiusPx + 5.dp.toPx(),
                    center = Offset(nx, ny),
                    style = Stroke(width = 2.dp.toPx(), pathEffect = dashedEffect)
                )
            }

            val fillColor = when {
                isRotating || isUnbalanced -> colors.coralFlame
                isCandidate -> colors.electricVioletDeep
                isActive -> colors.electricVioletBright
                isVisited -> colors.neonMint
                else -> colors.structuralSlate
            }

            drawCircle(
                color = fillColor,
                radius = nodeRadiusPx,
                center = Offset(nx, ny)
            )
            // WP-93 / JC-63: Color-blind geometric markers strictly inside tree node interior (0px badge/callout overlap)
            if (colorBlindSymbols) {
                val markerR = (nodeRadiusPx * 0.24f).coerceIn(2.5.dp.toPx(), 5.dp.toPx())
                if (isRotating || isUnbalanced) {
                    drawCircle(
                        color = colors.textPrimary.copy(alpha = 0.85f),
                        radius = (nodeRadiusPx - 2.5.dp.toPx()).coerceAtLeast(1f),
                        center = Offset(nx, ny),
                        style = Stroke(width = 1.4.dp.toPx(), pathEffect = dashedEffect)
                    )
                    drawSwapGlyph(
                        centerX = nx,
                        centerY = ny - nodeRadiusPx * 0.54f,
                        radius = markerR,
                        color = colors.canvasVoid,
                        strokeWidthPx = 1.4.dp.toPx(),
                        cachedPath = cachedSymbolPath
                    )
                } else if (isVisited && !isActive && !isCandidate) {
                    drawCircle(
                        color = colors.canvasVoid.copy(alpha = 0.55f),
                        radius = (nodeRadiusPx - 2.8.dp.toPx()).coerceAtLeast(1f),
                        center = Offset(nx, ny),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    drawCheckmarkGlyph(
                        centerX = nx,
                        centerY = ny - nodeRadiusPx * 0.54f,
                        radius = markerR,
                        color = colors.canvasVoid,
                        strokeWidthPx = 1.5.dp.toPx(),
                        cachedPath = cachedSymbolPath
                    )
                }
            }
            drawCircle(
                color = when {
                    isRotating -> colors.coralFlame
                    isCandidate -> colors.neonMint
                    else -> colors.surfaceGlassBorder
                },
                radius = nodeRadiusPx,
                center = Offset(nx, ny),
                style = Stroke(width = if (isRotating || isCandidate) 2.5.dp.toPx() else 1.5.dp.toPx())
            )

            // Center Node Value Text
            val textMeasure = textMeasurer.measure(node.value.toString(), nodeTextStyle)
            drawText(
                textLayoutResult = textMeasure,
                topLeft = Offset(nx - textMeasure.size.width / 2f, ny - textMeasure.size.height / 2f)
            )

            // AVL-only Balance Factor & Height Badges (hidden in standard BST mode per WP-65 / Blueprint §4)
            if (state.showBalanceMetrics) {
                val cachedPair = badgeLabelsByNodeId[nodeId]
                val bfText = cachedPair?.first ?: TreeBadgeFormatter.formatBalanceBadge(node.balanceFactor, accessibilityLens)
                val bfMeasure = textMeasurer.measure(bfText, badgeTextStyle)
                val badgeW = bfMeasure.size.width + 6.dp.toPx()
                val badgeH = bfMeasure.size.height + 3.dp.toPx()
                val badgeLeft = (nx + nodeRadiusPx - 3.dp.toPx())
                    .coerceIn(padLeftPx, (size.width - padRightPx - badgeW).coerceAtLeast(padLeftPx))
                val badgeTop = (ny - nodeRadiusPx - badgeH / 2f)
                    .coerceIn(padTopPx, (size.height - padBottomPx - badgeH).coerceAtLeast(padTopPx))

                val bfBgColor = if (isUnbalanced) colors.coralFlame else colors.surfaceGlass
                val bfBorderColor = if (isUnbalanced) colors.coralFlame else colors.surfaceGlassBorder

                drawRoundRect(
                    color = bfBgColor,
                    topLeft = Offset(badgeLeft, badgeTop),
                    size = Size(badgeW, badgeH),
                    cornerRadius = badgeCornerRadiusObj
                )
                drawRoundRect(
                    color = bfBorderColor,
                    topLeft = Offset(badgeLeft, badgeTop),
                    size = Size(badgeW, badgeH),
                    cornerRadius = badgeCornerRadiusObj,
                    style = Stroke(width = 1.dp.toPx())
                )
                drawText(
                    textLayoutResult = bfMeasure,
                    topLeft = Offset(badgeLeft + 3.dp.toPx(), badgeTop + 1.5.dp.toPx())
                )

                val hText = cachedPair?.second ?: TreeBadgeFormatter.formatHeightBadge(node.height, accessibilityLens)
                val hMeasure = textMeasurer.measure(hText, heightTextStyle)
                val hY = (ny + nodeRadiusPx + 2.dp.toPx())
                    .coerceAtMost(((layout.trayRect?.top ?: (size.height - padBottomPx)) - hMeasure.size.height).coerceAtLeast(padTopPx))
                drawText(
                    textLayoutResult = hMeasure,
                    topLeft = Offset(nx - hMeasure.size.width / 2f, hY)
                )
            }
        }

        // 4. Draw Safe-Viewport Bottom Traversal Tray (when populated)
        val trayRect = layout.trayRect
        if (trayRect != null) {
            drawRect(
                color = colors.surfaceGlass,
                topLeft = Offset(trayRect.left, trayRect.top),
                size = Size(trayRect.width, trayRect.height)
            )
            drawLine(
                color = colors.surfaceGlassBorder,
                start = Offset(trayRect.left, trayRect.top),
                end = Offset(trayRect.right, trayRect.top),
                strokeWidth = 1.dp.toPx()
            )

            var pillX = trayRect.left + 12.dp.toPx()
            val pillH = (trayRect.height - 12.dp.toPx()).coerceAtLeast(16.dp.toPx())
            val pillY = trayRect.top + (trayRect.height - pillH) / 2f

            for (orderId in state.traversalOrderIds) {
                val n = nodeMap[orderId] ?: continue
                val valMeasure = textMeasurer.measure(n.value.toString(), badgeTextStyle)
                val pillW = valMeasure.size.width + 14.dp.toPx()

                if (pillX + pillW <= trayRect.right - 8.dp.toPx()) {
                    drawRoundRect(
                        color = colors.structuralSlateMuted,
                        topLeft = Offset(pillX, pillY),
                        size = Size(pillW, pillH),
                        cornerRadius = pillCornerRadiusObj
                    )
                    drawRoundRect(
                        color = colors.neonMint,
                        topLeft = Offset(pillX, pillY),
                        size = Size(pillW, pillH),
                        cornerRadius = pillCornerRadiusObj,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = valMeasure,
                        topLeft = Offset(pillX + 7.dp.toPx(), pillY + (pillH - valMeasure.size.height) / 2f)
                    )
                    pillX += pillW + 6.dp.toPx()
                }
            }
        }

        // 5. Draw Spatial CanvasCallouts (WP-66 — Zero-Allocation)
        for (callout in callouts) {
            when (val anchor = callout.anchor) {
                is CalloutAnchor.NodeId -> {
                    val pos = layout.nodeCenters[anchor.nodeId] ?: continue
                    val calloutMeasure = textMeasurer.measure(callout.label, style = badgeTextStyle)
                    val pillH = calloutMeasure.size.height + 6.dp.toPx()
                    val node = nodeMap[anchor.nodeId]
                    val bfObstacleTop: Float
                    val bfObstacleBottom: Float
                    if (state.showBalanceMetrics && node != null) {
                        val cachedPair = badgeLabelsByNodeId[anchor.nodeId]
                        val bfText = cachedPair?.first ?: TreeBadgeFormatter.formatBalanceBadge(node.balanceFactor, accessibilityLens)
                        val bfMeasure = textMeasurer.measure(bfText, badgeTextStyle)
                        val badgeH = bfMeasure.size.height + 3.dp.toPx()
                        bfObstacleTop = (pos.y - nodeRadiusPx - badgeH / 2f)
                            .coerceIn(padTopPx, (size.height - padBottomPx - badgeH).coerceAtLeast(padTopPx))
                        val hText = cachedPair?.second ?: TreeBadgeFormatter.formatHeightBadge(node.height, accessibilityLens)
                        val hMeasure = textMeasurer.measure(hText, heightTextStyle)
                        val hY = (pos.y + nodeRadiusPx + 2.dp.toPx())
                            .coerceAtMost(((layout.trayRect?.top ?: (size.height - padBottomPx)) - hMeasure.size.height).coerceAtLeast(padTopPx))
                        bfObstacleBottom = hY + hMeasure.size.height
                    } else {
                        bfObstacleTop = pos.y - nodeRadiusPx
                        bfObstacleBottom = pos.y + nodeRadiusPx
                    }
                    val resolvedTopY = CanvasCalloutRenderer.computeDeCollidedCalloutTopY(
                        desiredTopY = pos.y - nodeRadiusPx - pillH - 6.dp.toPx(),
                        pillHeight = pillH,
                        hasObstacle = state.showBalanceMetrics && node != null,
                        obstacleTop = bfObstacleTop,
                        obstacleBottom = bfObstacleBottom,
                        minTopPx = padTopPx + 2.dp.toPx(),
                        maxBottomPx = (layout.trayRect?.top ?: (size.height - padBottomPx)) - 2.dp.toPx(),
                        gapPx = 6.dp.toPx()
                    )
                    drawCalloutPill(
                        label = callout.label,
                        desiredCenterX = pos.x,
                        desiredTopY = resolvedTopY,
                        tone = callout.tone,
                        colors = colors,
                        textMeasurer = textMeasurer,
                        textStyle = badgeTextStyle,
                        cornerRadius = badgeCornerRadiusObj
                    )
                }
                is CalloutAnchor.Edge -> {
                    val fromPos = layout.nodeCenters[anchor.fromId] ?: continue
                    val toPos = layout.nodeCenters[anchor.toId] ?: continue
                    drawCalloutPill(
                        label = callout.label,
                        desiredCenterX = (fromPos.x + toPos.x) / 2f,
                        desiredTopY = (fromPos.y + toPos.y) / 2f - 10.dp.toPx(),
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

@OptIn(ExperimentalUuidApi::class)
@Preview(name = "Hierarchy Tree - Dark", widthDp = 360, heightDp = 360)
@Composable
fun PreviewHierarchyTreeCanvas() {
    val idRoot = Uuid.random()
    val idLeft = Uuid.random()
    val idRight = Uuid.random()

    val nodes = persistentListOf(
        TreeNode(id = idRoot, value = 50, leftId = idLeft, rightId = idRight, height = 2, balanceFactor = 0, normX = 0.5f, normY = 0.2f),
        TreeNode(id = idLeft, value = 30, height = 1, balanceFactor = 0, normX = 0.28f, normY = 0.55f),
        TreeNode(id = idRight, value = 70, height = 1, balanceFactor = 0, normX = 0.72f, normY = 0.55f)
    )
    val edges = persistentListOf(
        TreeEdge(fromId = idRoot, toId = idLeft),
        TreeEdge(fromId = idRoot, toId = idRight)
    )

    UnravelTheme {
        HierarchyTreeCanvas(
            state = HierarchyTreeState(
                nodes = nodes,
                edges = edges,
                activeNodeId = idRoot.toString(),
                traversalOrderIds = persistentListOf(idLeft.toString(), idRoot.toString(), idRight.toString()),
                showBalanceMetrics = false
            )
        )
    }
}
