package com.unravel.core.canvasrenderer.accessibility

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.SpatialMode
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList

/**
 * WP-93 / JC-62: Screen-reader and Switch-Access action descriptor exposed via
 * Compose [Modifier.semantics] `customActions` on all 4 interactive canvases.
 */
@Immutable
data class CanvasAccessibilityAction(
    val label: String,
    val onTrigger: () -> Unit
)

/**
 * Attaches plain-English `contentDescription` and TalkBack `customActions` to a custom Canvas.
 */
fun Modifier.canvasAccessibilitySemantics(
    summary: String,
    customActions: ImmutableList<CanvasAccessibilityAction>
): Modifier = this.semantics {
    this.contentDescription = summary
    if (customActions.isNotEmpty()) {
        this.customActions = customActions.map { action ->
            CustomAccessibilityAction(label = action.label) {
                action.onTrigger()
                true
            }
        }
    }
}

/**
 * Pure, plain-English TalkBack summary builder for any [VisualStructureState].
 * Keeps beginner-friendly wording in [ExperienceLens.EVERYDAY] and technical precision
 * in [ExperienceLens.TECHNICAL_CODE].
 */
fun buildCanvasAccessibilitySummary(
    structureState: VisualStructureState,
    lens: ExperienceLens = ExperienceLens.EVERYDAY
): String = when (structureState) {
    is VisualStructureState.ArrayState -> buildArraySummary(structureState, lens)
    is VisualStructureState.LinkedNodeState -> buildLinkedSummary(structureState, lens)
    is VisualStructureState.HierarchyTreeState -> buildTreeSummary(structureState, lens)
    is VisualStructureState.SpatialGridGraphState -> buildSpatialGraphSummary(structureState, lens)
}

fun buildArraySummary(
    state: VisualStructureState.ArrayState,
    lens: ExperienceLens = ExperienceLens.EVERYDAY
): String {
    val count = state.items.size
    val previewValues = state.items.take(8).joinToString(", ") { it.value.toString() }
    val suffix = if (count > 8) ", and ${count - 8} more" else ""
    val parts = mutableListOf<String>()

    if (lens == ExperienceLens.EVERYDAY) {
        parts += "Row of $count items: $previewValues$suffix."
        if (state.sortedIndices.isNotEmpty()) {
            parts += "${state.sortedIndices.size} locked in final place."
        }
        if (state.mutatingIndices.isNotEmpty()) {
            val posList = state.mutatingIndices.sorted().joinToString(" and ") { (it + 1).toString() }
            parts += "Changing positions $posList."
        } else if (state.activeIndices.isNotEmpty()) {
            val posList = state.activeIndices.sorted().joinToString(" and ") { (it + 1).toString() }
            parts += "Checking positions $posList."
        }
        if (state.pointers.isNotEmpty()) {
            val markers = state.pointers.entries.joinToString(", ") { (k, v) -> "$k at position ${v + 1}" }
            parts += "Markers: $markers."
        }
    } else {
        parts += "Array of $count elements: [$previewValues$suffix]."
        if (state.sortedIndices.isNotEmpty()) {
            parts += "${state.sortedIndices.size} sorted."
        }
        if (state.mutatingIndices.isNotEmpty()) {
            parts += "Mutating indices ${state.mutatingIndices.sorted().joinToString(", ")}."
        } else if (state.activeIndices.isNotEmpty()) {
            parts += "Active indices ${state.activeIndices.sorted().joinToString(", ")}."
        }
        if (state.pointers.isNotEmpty()) {
            val ptrs = state.pointers.entries.joinToString(", ") { (k, v) -> "$k=$v" }
            parts += "Pointers: $ptrs."
        }
    }
    return parts.joinToString(" ")
}

fun buildLinkedSummary(
    state: VisualStructureState.LinkedNodeState,
    lens: ExperienceLens = ExperienceLens.EVERYDAY
): String {
    val count = state.nodes.size
    val values = state.nodes.take(8).joinToString(", ") { it.value.toString() }
    val valueById = state.nodes.associate { it.id.toString() to it.value }
    val parts = mutableListOf<String>()

    if (lens == ExperienceLens.EVERYDAY) {
        parts += "Chain of $count connected items: $values."
        if (state.lockedNodeIds.isNotEmpty()) {
            parts += "${state.lockedNodeIds.size} locked in place."
        }
        if (state.isCycleDetected) {
            parts += "A repeating loop was found."
        }
        if (state.pointers.isNotEmpty()) {
            val markers = state.pointers.entries.mapNotNull { (k, id) ->
                valueById[id]?.let { v -> "$k at $v" }
            }
            if (markers.isNotEmpty()) {
                parts += "Markers: ${markers.joinToString(", ")}."
            }
        }
    } else {
        parts += "Linked structure with $count nodes: $values."
        if (state.lockedNodeIds.isNotEmpty()) {
            parts += "${state.lockedNodeIds.size} locked nodes."
        }
        if (state.isCycleDetected) {
            parts += "Cycle detected."
        }
        if (state.pointers.isNotEmpty()) {
            val ptrs = state.pointers.entries.mapNotNull { (k, id) ->
                valueById[id]?.let { v -> "$k->$v" }
            }
            if (ptrs.isNotEmpty()) {
                parts += "Pointers: ${ptrs.joinToString(", ")}."
            }
        }
    }
    return parts.joinToString(" ")
}

fun buildTreeSummary(
    state: VisualStructureState.HierarchyTreeState,
    lens: ExperienceLens = ExperienceLens.EVERYDAY
): String {
    val valueById = state.nodes.associate { it.id.toString() to it.value }
    val activeVal = state.activeNodeId?.let { valueById[it] }
    val rotatingVal = state.rotatingSubtreeRootId?.let { valueById[it] }
    val parts = mutableListOf<String>()

    if (lens == ExperienceLens.EVERYDAY) {
        parts += "Branching tree with ${state.nodes.size} values."
        if (activeVal != null) {
            parts += "Currently checking $activeVal."
        }
        if (rotatingVal != null) {
            parts += "Rebalancing around $rotatingVal."
        }
        if (state.visitedNodeIds.isNotEmpty()) {
            parts += "${state.visitedNodeIds.size} visited."
        }
        if (state.candidateNodeIds.isNotEmpty()) {
            val choices = state.candidateNodeIds.mapNotNull { valueById[it] }.joinToString(" or ")
            parts += "Next choices highlighted: $choices."
        }
    } else {
        parts += "Binary tree with ${state.nodes.size} nodes."
        if (activeVal != null) {
            parts += "Active node $activeVal."
        }
        if (rotatingVal != null) {
            parts += "Rotating subtree root $rotatingVal."
        }
        if (state.visitedNodeIds.isNotEmpty()) {
            parts += "${state.visitedNodeIds.size} visited nodes."
        }
        if (state.candidateNodeIds.isNotEmpty()) {
            val choices = state.candidateNodeIds.mapNotNull { valueById[it] }.joinToString(", ")
            parts += "Candidates: $choices."
        }
    }
    return parts.joinToString(" ")
}

fun buildSpatialGraphSummary(
    state: VisualStructureState.SpatialGridGraphState,
    lens: ExperienceLens = ExperienceLens.EVERYDAY
): String {
    val total = state.vertices.size
    val obstacles = state.vertices.count { it.isObstacle }
    val visited = state.visitedIds.size
    val frontier = state.frontierIds.size
    val pathLen = state.shortestPathIds.size
    val parts = mutableListOf<String>()

    if (lens == ExperienceLens.EVERYDAY) {
        val kind = if (state.mode == SpatialMode.GRID_2D) "Grid map" else "Connected map"
        parts += "$kind with $total spots" + if (obstacles > 0) " and $obstacles blocked walls." else "."
        if (visited > 0) parts += "$visited checked."
        if (frontier > 0) parts += "$frontier waiting on the edge."
        if (pathLen > 0) parts += "Shortest route highlights $pathLen spots."
    } else {
        val kind = if (state.mode == SpatialMode.GRID_2D) "2D grid graph" else "Graph"
        parts += "$kind with $total vertices" + if (obstacles > 0) " ($obstacles obstacles)." else "."
        if (visited > 0) parts += "$visited visited."
        if (frontier > 0) parts += "$frontier in frontier."
        if (pathLen > 0) parts += "Shortest path length $pathLen."
    }
    return parts.joinToString(" ")
}

/**
 * WP-93 / JC-63: Zero-allocation geometric color-blind redundancy glyphs drawn strictly
 * inside bar/node/cell bounds using a caller-owned pre-allocated [Path].
 */
object ColorBlindSymbolRenderer {

    /**
     * Draws a crisp ✓ lock checkmark centered at ([centerX], [centerY]) within [radius].
     * Reuses [cachedPath] (0 heap allocations in onDraw).
     */
    fun DrawScope.drawCheckmarkGlyph(
        centerX: Float,
        centerY: Float,
        radius: Float,
        color: Color,
        strokeWidthPx: Float,
        cachedPath: Path
    ) {
        if (radius <= 1f) return
        cachedPath.reset()
        cachedPath.moveTo(centerX - radius * 0.65f, centerY + radius * 0.05f)
        cachedPath.lineTo(centerX - radius * 0.15f, centerY + radius * 0.55f)
        cachedPath.lineTo(centerX + radius * 0.70f, centerY - radius * 0.50f)
        drawPath(
            path = cachedPath,
            color = color,
            style = Stroke(
                width = strokeWidthPx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }

    /**
     * Draws a crisp ⇄ opposing-arrows swap/mutation glyph centered at ([centerX], [centerY])
     * within [radius]. Reuses [cachedPath] (0 heap allocations in onDraw).
     */
    fun DrawScope.drawSwapGlyph(
        centerX: Float,
        centerY: Float,
        radius: Float,
        color: Color,
        strokeWidthPx: Float,
        cachedPath: Path
    ) {
        if (radius <= 1f) return
        val yTop = centerY - radius * 0.32f
        val yBot = centerY + radius * 0.32f
        val xLeft = centerX - radius * 0.65f
        val xRight = centerX + radius * 0.65f
        val head = radius * 0.32f

        cachedPath.reset()
        // Top arrow -> right
        cachedPath.moveTo(xLeft, yTop)
        cachedPath.lineTo(xRight, yTop)
        cachedPath.moveTo(xRight - head, yTop - head * 0.85f)
        cachedPath.lineTo(xRight, yTop)
        cachedPath.lineTo(xRight - head, yTop + head * 0.85f)
        // Bottom arrow <- left
        cachedPath.moveTo(xRight, yBot)
        cachedPath.lineTo(xLeft, yBot)
        cachedPath.moveTo(xLeft + head, yBot - head * 0.85f)
        cachedPath.lineTo(xLeft, yBot)
        cachedPath.lineTo(xLeft + head, yBot + head * 0.85f)

        drawPath(
            path = cachedPath,
            color = color,
            style = Stroke(
                width = strokeWidthPx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
