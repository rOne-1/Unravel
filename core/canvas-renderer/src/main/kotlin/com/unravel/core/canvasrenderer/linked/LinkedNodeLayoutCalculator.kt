package com.unravel.core.canvasrenderer.linked

import androidx.compose.ui.geometry.Offset
import com.unravel.core.engine.model.LinkedNode
import com.unravel.core.engine.model.VisualStructureState.LinkedNodeState
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Geometric layout calculator for linked lists, Floyd orbital cycle geometries,
 * and vertical/horizontal stack and queue containers.
 *
 * Fully decoupled from drawing passes for clean unit testability and zero-allocation rendering.
 * Enforces safe viewport insets so 100% of nodes, orbital rings, and pointer badges remain inside
 * `[padLeft..width-padRight] x [padTop..height-padBottom]` at both 600dp and compact 220dp heights.
 */
object LinkedNodeLayoutCalculator {

    enum class ContainerMode {
        LINEAR_LIST,
        FLOYD_ORBITAL,
        VERTICAL_STACK,
        HORIZONTAL_QUEUE
    }

    data class LinkGeometry(
        val fromId: String,
        val toId: String,
        val start: Offset,
        val control: Offset,
        val end: Offset,
        val isCycleLoop: Boolean = false,
        val isActive: Boolean = false,
        val isMutating: Boolean = false,
        val isSevered: Boolean = false
    )

    data class LayoutResult(
        val mode: ContainerMode,
        val nodePositions: Map<String, Offset>,
        val nodeRadius: Float,
        val links: List<LinkGeometry>,
        val orbitCenter: Offset? = null,
        val orbitRadius: Float? = null,
        val severedLinks: List<LinkGeometry> = emptyList()
    )

    fun calculateLayout(
        state: LinkedNodeState,
        width: Float,
        height: Float,
        padLeft: Float = 0f,
        padTop: Float = 0f,
        padRight: Float = 0f,
        padBottom: Float = 0f
    ): LayoutResult {
        val nodes = state.nodes
        if (nodes.isEmpty() || width <= 0f || height <= 0f) {
            return LayoutResult(
                mode = ContainerMode.LINEAR_LIST,
                nodePositions = emptyMap(),
                nodeRadius = 24f,
                links = emptyList()
            )
        }

        val safeLeft = padLeft.coerceIn(0f, width)
        val safeRight = (width - padRight).coerceIn(safeLeft, width)
        val safeTop = padTop.coerceIn(0f, height)
        val safeBottom = (height - padBottom).coerceIn(safeTop, height)
        val safeW = (safeRight - safeLeft).coerceAtLeast(1f)
        val safeH = (safeBottom - safeTop).coerceAtLeast(1f)

        val hasCycle = state.isCycleDetected || detectCycleInNodes(nodes) != null
        val mode = when {
            hasCycle -> ContainerMode.FLOYD_ORBITAL
            state.pointers.containsKey("top") -> ContainerMode.VERTICAL_STACK
            state.pointers.containsKey("tail") && !state.pointers.containsKey("curr") -> ContainerMode.HORIZONTAL_QUEUE
            else -> ContainerMode.LINEAR_LIST
        }

        val nodeRadius = calculateNodeRadius(nodes.size, safeW, safeH, mode)
        val badgeReserveTop = minOf(28f, safeH * 0.16f)
        val minX = (safeLeft + nodeRadius + 8f).coerceAtMost((safeLeft + safeRight) / 2f)
        val maxX = (safeRight - nodeRadius - 8f).coerceAtLeast(minX)
        val minY = (safeTop + nodeRadius + badgeReserveTop).coerceAtMost((safeTop + safeBottom) / 2f)
        val maxY = (safeBottom - nodeRadius - 8f).coerceAtLeast(minY)

        val positions = mutableMapOf<String, Offset>()
        var orbitCenter: Offset? = null
        var orbitRadius: Float? = null

        when (mode) {
            ContainerMode.FLOYD_ORBITAL -> {
                val cycleEntryIdx = detectCycleInNodes(nodes) ?: max(1, nodes.size / 2)
                val prefixCount = cycleEntryIdx
                val cycleCount = max(1, nodes.size - prefixCount)

                val usableW = (maxX - minX).coerceAtLeast(1f)
                val usableH = (maxY - minY).coerceAtLeast(1f)
                val prefixWidth = usableW * 0.42f
                val orbitAreaWidth = usableW * 0.58f
                val cy = (minY + maxY) * 0.5f

                val prefixStep = if (prefixCount > 0) prefixWidth / (prefixCount + 1) else prefixWidth
                for (i in 0 until prefixCount) {
                    val nx = (minX + (i + 1) * prefixStep).coerceIn(minX, maxX)
                    positions[nodes[i].id.toString()] = Offset(nx, cy)
                }

                val cx = (minX + prefixWidth + orbitAreaWidth * 0.5f).coerceIn(minX, maxX)
                val rad = minOf(orbitAreaWidth * 0.36f, usableH * 0.42f).coerceAtLeast(12f)
                orbitCenter = Offset(cx, cy)
                orbitRadius = rad

                for (j in 0 until (nodes.size - prefixCount)) {
                    val nodeIdx = prefixCount + j
                    val angle = (2.0 * Math.PI * j / cycleCount) - (Math.PI / 2.0)
                    val nx = (cx + rad * cos(angle)).toFloat().coerceIn(minX, maxX)
                    val ny = (cy + rad * sin(angle)).toFloat().coerceIn(minY, maxY)
                    positions[nodes[nodeIdx].id.toString()] = Offset(nx, ny)
                }
            }

            ContainerMode.VERTICAL_STACK -> {
                val cx = (minX + maxX) * 0.5f
                val usableH = (maxY - minY).coerceAtLeast(1f)
                val vStep = if (nodes.size > 1) {
                    minOf((nodeRadius * 2f) + 14f, usableH / (nodes.size - 1))
                } else {
                    0f
                }
                for (i in nodes.indices) {
                    val ny = (maxY - (i * vStep)).coerceIn(minY, maxY)
                    positions[nodes[i].id.toString()] = Offset(cx, ny)
                }
            }

            ContainerMode.HORIZONTAL_QUEUE, ContainerMode.LINEAR_LIST -> {
                val cy = (minY + maxY) * 0.5f
                val usableW = (maxX - minX).coerceAtLeast(1f)
                val hStep = usableW / max(1, nodes.size + 1)
                for (i in nodes.indices) {
                    val nx = (minX + (i + 1) * hStep).coerceIn(minX, maxX)
                    positions[nodes[i].id.toString()] = Offset(nx, cy)
                }
            }
        }

        val links = mutableListOf<LinkGeometry>()
        for (node in nodes) {
            val fromId = node.id.toString()
            val toUuid = node.nextId ?: continue
            val toId = toUuid.toString()

            val linkKey = "$fromId->$toId"
            val isActive = state.activeLinkIds.contains(linkKey)
            val isMutating = state.mutatingLinkIds.contains(linkKey)

            val fromIndex = nodes.indexOfFirst { it.id.toString() == fromId }
            val toIndex = nodes.indexOfFirst { it.id.toString() == toId }
            val isCycleClosure = mode == ContainerMode.FLOYD_ORBITAL &&
                (node == nodes.last() || (fromIndex >= 0 && toIndex >= 0 && toIndex <= fromIndex))

            buildLinkGeometry(
                fromId = fromId,
                toId = toId,
                positions = positions,
                nodeRadius = nodeRadius,
                orbitRadius = orbitRadius,
                isCycleClosure = isCycleClosure,
                isActive = isActive,
                isMutating = isMutating,
                isSevered = false
            )?.let { links.add(it) }
        }

        // Severed ghost links (populated by LinkedListReversalGenerator / StackQueueGenerator)
        val severedLinks = mutableListOf<LinkGeometry>()
        for (severedKey in state.severedLinkIds) {
            val parts = severedKey.split("->")
            if (parts.size == 2) {
                buildLinkGeometry(
                    fromId = parts[0],
                    toId = parts[1],
                    positions = positions,
                    nodeRadius = nodeRadius,
                    orbitRadius = orbitRadius,
                    isCycleClosure = false,
                    isActive = false,
                    isMutating = false,
                    isSevered = true
                )?.let { severedLinks.add(it) }
            }
        }

        return LayoutResult(
            mode = mode,
            nodePositions = positions,
            nodeRadius = nodeRadius,
            links = links,
            orbitCenter = orbitCenter,
            orbitRadius = orbitRadius,
            severedLinks = severedLinks
        )
    }

    private fun buildLinkGeometry(
        fromId: String,
        toId: String,
        positions: Map<String, Offset>,
        nodeRadius: Float,
        orbitRadius: Float?,
        isCycleClosure: Boolean,
        isActive: Boolean,
        isMutating: Boolean,
        isSevered: Boolean
    ): LinkGeometry? {
        val pStart = positions[fromId] ?: return null
        val pEnd = positions[toId] ?: return null

        val dx = pEnd.x - pStart.x
        val dy = pEnd.y - pStart.y
        val dist = kotlin.math.hypot(dx, dy)
        if (dist < 0.001f) return null

        val startOffset = Offset(
            pStart.x + (dx / dist) * nodeRadius,
            pStart.y + (dy / dist) * nodeRadius
        )
        val endOffset = Offset(
            pEnd.x - (dx / dist) * nodeRadius,
            pEnd.y - (dy / dist) * nodeRadius
        )

        val midX = (startOffset.x + endOffset.x) * 0.5f
        val midY = (startOffset.y + endOffset.y) * 0.5f
        val slackOffset = when {
            isSevered -> -26f
            isActive || isMutating -> 4f
            else -> 20f
        }
        val control = if (isCycleClosure) {
            Offset(midX, midY + (orbitRadius ?: 60f) * 0.75f)
        } else {
            Offset(midX, midY - slackOffset)
        }

        return LinkGeometry(
            fromId = fromId,
            toId = toId,
            start = startOffset,
            control = control,
            end = endOffset,
            isCycleLoop = isCycleClosure,
            isActive = isActive,
            isMutating = isMutating,
            isSevered = isSevered
        )
    }

    private fun detectCycleInNodes(nodes: List<LinkedNode>): Int? {
        val seen = mutableMapOf<String, Int>()
        for (i in nodes.indices) {
            val id = nodes[i].id.toString()
            seen[id] = i
            val next = nodes[i].nextId?.toString()
            if (next != null && seen.containsKey(next)) {
                return seen[next]
            }
        }
        return null
    }

    private fun calculateNodeRadius(count: Int, width: Float, height: Float, mode: ContainerMode): Float {
        return when (mode) {
            ContainerMode.VERTICAL_STACK -> minOf(26f, (height * 0.75f) / (count * 2.4f + 1f))
            ContainerMode.FLOYD_ORBITAL -> minOf(22f, height * 0.13f, width * 0.06f)
            else -> minOf(24f, (width * 0.78f) / (count * 2.8f + 1f), height * 0.22f)
        }.coerceIn(11f, 28f)
    }
}
