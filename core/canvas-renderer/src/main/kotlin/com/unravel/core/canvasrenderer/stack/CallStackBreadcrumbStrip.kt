package com.unravel.core.canvasrenderer.stack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.CanvasVoid
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.CallStackFrame
import com.unravel.core.engine.model.ExperienceLens
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Pure formatting and ordering helper for [CallStackBreadcrumbStrip] (WP-67 / DEFECT-BETA-009).
 */
object CallStackBreadcrumbFormatter {

    /**
     * Orders call stack frames from outermost root call (left) to deepest active frame (right).
     * Engine generators push the active frame at index 0, so reversing yields root-to-active order.
     */
    fun orderRootToActive(callStack: List<CallStackFrame>): List<CallStackFrame> =
        callStack.asReversed()

    /**
     * Formats a compact breadcrumb chip signature such as `quickSort(0, 9)`.
     */
    fun formatChipLabel(frame: CallStackFrame): String {
        if (frame.parameters.isEmpty()) return "${frame.functionName}()"
        val compactArgs = frame.parameters.values.joinToString(",")
        return "${frame.functionName}($compactArgs)"
    }

    /**
     * Lens-aware breadcrumb chip label (WP-104):
     * - [ExperienceLens.EVERYDAY]: plain step group such as `Split (0 to 9)` or `Merge (0 to 4)`.
     * - [ExperienceLens.TECHNICAL_CODE]: compact function signature such as `quickSort(0,9)`.
     */
    fun formatChipLabel(frame: CallStackFrame, lens: ExperienceLens): String {
        if (lens == ExperienceLens.TECHNICAL_CODE) return formatChipLabel(frame)
        val friendlyName = when (frame.functionName.lowercase()) {
            "quicksort", "partition" -> "Split"
            "mergesort" -> "Sort"
            "merge" -> "Merge"
            "binarysearch" -> "Search"
            "insert", "avlinsert", "bstinsert" -> "Add"
            "delete", "avldelete", "bstdelete" -> "Remove"
            "dfs", "bfs" -> "Explore"
            else -> frame.functionName
                .replace(Regex("([a-z])([A-Z])"), "$1 $2")
                .replace('_', ' ')
                .replaceFirstChar { it.uppercase() }
        }
        if (frame.parameters.isEmpty()) return friendlyName
        val low = frame.parameters["low"] ?: frame.parameters["left"] ?: frame.parameters["start"]
        val high = frame.parameters["high"] ?: frame.parameters["right"] ?: frame.parameters["end"]
        return if (low != null && high != null) {
            "$friendlyName ($low to $high)"
        } else {
            "$friendlyName (${frame.parameters.values.joinToString(", ")})"
        }
    }

    /**
     * Formats 1-based depth badge enforcing the invariant `currentDepth <= effectiveMax` (DEFECT-BETA-009).
     */
    fun formatDepthBadge(currentDepth: Int, maxDepth: Int): String =
        formatDepthBadge(currentDepth = currentDepth, maxDepth = maxDepth, lens = ExperienceLens.TECHNICAL_CODE)

    /**
     * Lens-aware 1-based depth badge (WP-104):
     * - [ExperienceLens.EVERYDAY]: `LEVEL X/Y`
     * - [ExperienceLens.TECHNICAL_CODE]: `DEPTH X/Y`
     */
    fun formatDepthBadge(currentDepth: Int, maxDepth: Int, lens: ExperienceLens): String {
        val safeCurrent = currentDepth.coerceAtLeast(0)
        val safeMax = maxOf(safeCurrent, maxDepth.coerceAtLeast(0))
        val prefix = if (lens == ExperienceLens.EVERYDAY) "LEVEL" else "DEPTH"
        return "$prefix $safeCurrent/$safeMax"
    }
}

/**
 * Compact 32.dp-tall non-occluding horizontal call-stack breadcrumb strip designed for Zone 2 (WP-67).
 * Auto-scrolls to the deepest active frame and exposes a tap-to-toggle anchored popover for parent inspection.
 */
@Composable
fun CallStackBreadcrumbStrip(
    callStack: ImmutableList<CallStackFrame>,
    maxRecursionDepth: Int,
    modifier: Modifier = Modifier,
    experienceLens: ExperienceLens = ExperienceLens.EVERYDAY
) {
    if (callStack.isEmpty()) return

    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val listState = rememberLazyListState()
    var popoverExpanded by remember { mutableStateOf(false) }

    val orderedFrames = remember(callStack) {
        CallStackBreadcrumbFormatter.orderRootToActive(callStack)
    }

    LaunchedEffect(orderedFrames.size) {
        if (orderedFrames.isNotEmpty()) {
            listState.animateScrollToItem(orderedFrames.lastIndex)
        }
    }

    val depthLabel = CallStackBreadcrumbFormatter.formatDepthBadge(
        currentDepth = callStack.size,
        maxDepth = maxRecursionDepth,
        lens = experienceLens
    )
    val stripShape = RoundedCornerShape(8.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(stripShape)
            .background(colors.surfaceGlass)
            .border(1.dp, colors.surfaceGlassBorder, stripShape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(
                items = orderedFrames,
                key = { index, frame -> "${frame.id}-$index" }
            ) { index, frame ->
                val isActive = index == orderedFrames.lastIndex
                val chipShape = RoundedCornerShape(6.dp)
                val chipBg = if (isActive) colors.electricVioletDeep.copy(alpha = 0.45f) else colors.structuralSlateMuted
                val chipBorder = if (isActive) colors.electricVioletBright else colors.surfaceGlassBorder

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) {
                        Text(
                            text = "▸",
                            style = typography.hudMicroLabel.copy(color = colors.textTelemetry),
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(chipBg)
                            .border(1.dp, chipBorder, chipShape)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = CallStackBreadcrumbFormatter.formatChipLabel(frame, experienceLens),
                            style = typography.hudMicroLabel.copy(
                                color = if (isActive) colors.textPrimary else colors.textTelemetry,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Right-anchored tappable [DEPTH X/Y] badge with inspector popover (>= 48.dp rendered touch bounds)
        Box {
            val badgeShape = RoundedCornerShape(6.dp)
            Box(
                modifier = Modifier.unravelAccessibleClick(
                    contentDescription = "Inspect active call stack, $depthLabel",
                    role = Role.Button,
                    stateDescription = if (popoverExpanded) "Expanded" else "Collapsed",
                    onClick = { popoverExpanded = !popoverExpanded }
                ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(badgeShape)
                        .background(colors.structuralSlate)
                        .border(1.dp, colors.electricVioletBright.copy(alpha = 0.7f), badgeShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = depthLabel,
                        style = typography.hudMicroLabel.copy(
                            color = if (callStack.size >= 8) colors.coralFlame else colors.neonMint,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }

            DropdownMenu(
                expanded = popoverExpanded,
                onDismissRequest = { popoverExpanded = false },
                modifier = Modifier
                    .widthIn(min = 200.dp, max = 280.dp)
                    .background(colors.canvasVoid)
                    .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(8.dp))
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isEveryday = experienceLens == ExperienceLens.EVERYDAY
                    Text(
                        text = if (isEveryday) "ACTIVE STEP LAYERS ($depthLabel)" else "ACTIVE CALL STACK ($depthLabel)",
                        style = typography.hudMicroLabel.copy(
                            color = colors.electricVioletBright,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    callStack.forEachIndexed { idx, frame ->
                        val isTop = idx == 0
                        val params = frame.parameters.entries.joinToString(", ") { "${it.key}=${it.value}" }
                        val frameRowText = if (isEveryday) {
                            CallStackBreadcrumbFormatter.formatChipLabel(frame, experienceLens)
                        } else {
                            "${frame.functionName}($params)"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isTop) colors.structuralSlate else colors.structuralSlateMuted)
                                .border(
                                    1.dp,
                                    if (isTop) colors.electricVioletBright else colors.surfaceGlassBorder,
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "#${callStack.size - idx}",
                                    style = typography.hudMicroLabel.copy(color = colors.textTelemetry)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = frameRowText,
                                    style = typography.hudMicroLabel.copy(
                                        color = if (isTop) colors.textPrimary else colors.textTelemetry
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalUuidApi::class)
@Preview(name = "CallStackBreadcrumbStrip - Dark", widthDp = 360)
@Composable
private fun PreviewCallStackBreadcrumbStrip() {
    val stack = persistentListOf(
        CallStackFrame(
            id = Uuid.random(),
            functionName = "quickSort",
            parameters = persistentMapOf("low" to "0", "high" to "3"),
            depth = 2
        ),
        CallStackFrame(
            id = Uuid.random(),
            functionName = "quickSort",
            parameters = persistentMapOf("low" to "0", "high" to "9"),
            depth = 1
        )
    )
    UnravelTheme {
        Box(
            modifier = Modifier
                .background(CanvasVoid)
                .padding(8.dp)
        ) {
            CallStackBreadcrumbStrip(callStack = stack, maxRecursionDepth = 3)
        }
    }
}
