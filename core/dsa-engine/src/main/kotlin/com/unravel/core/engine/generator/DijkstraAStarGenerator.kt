package com.unravel.core.engine.generator

import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmGenerator
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.CalloutAnchor
import com.unravel.core.engine.model.CanvasCallout
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.HapticCue
import com.unravel.core.engine.model.SemanticTone
import com.unravel.core.engine.model.SpatialMode
import com.unravel.core.engine.model.SpatialVertex
import com.unravel.core.engine.model.StepActionCategory
import com.unravel.core.engine.model.StepNarrative
import com.unravel.core.engine.model.VariableWatch
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Cluster 4: Dijkstra & A* Shortest Path Sequence Generator.
 * Supports selectable sub-variants (`astar_manhattan` vs `dijkstra_uniform`),
 * populates `heuristicMap`, honors weighted cells (`weight > 1`),
 * and enforces deterministic PriorityQueue tie-breaking (`fScore -> hScore -> gridRow -> gridCol`).
 */
class DijkstraAStarGenerator(
    val useAStar: Boolean = false
) : AlgorithmGenerator<VisualStructureState.SpatialGridGraphState> {

    override val algorithmId: AlgorithmId = AlgorithmId.DIJKSTRA_ASTAR

    private data class PQNode(
        val vertexId: String,
        val fScore: Int,
        val hScore: Int,
        val gScore: Int,
        val gridRow: Int,
        val gridCol: Int
    )

    override fun generateFrames(initialState: VisualStructureState.SpatialGridGraphState): ImmutableList<AlgorithmFrame> =
        generateInternal(initialState, aStarMode = useAStar)

    override fun generateFrames(
        initialState: VisualStructureState.SpatialGridGraphState,
        variantId: String
    ): ImmutableList<AlgorithmFrame> {
        val aStarMode = when (variantId) {
            "astar_manhattan" -> true
            "dijkstra_uniform" -> false
            else -> useAStar
        }
        return generateInternal(initialState, aStarMode = aStarMode)
    }

    private fun vertexName(v: SpatialVertex?): String {
        if (v == null) return "?"
        return v.label.ifBlank { "(${v.gridRow},${v.gridCol})" }
    }

    private fun generateInternal(
        initialState: VisualStructureState.SpatialGridGraphState,
        aStarMode: Boolean
    ): ImmutableList<AlgorithmFrame> {
        val state = if (initialState.vertices.isNotEmpty()) {
            initialState
        } else {
            GraphLayoutEngine.layoutGrid(
                rows = 5,
                cols = 5,
                obstacles = setOf(Pair(2, 1), Pair(2, 2), Pair(2, 3))
            )
        }

        val accumulator = FrameAccumulator(algorithmId)
        val vertices = state.vertices
        val vertexMap = vertices.associateBy { it.id.toString() }

        val startId = state.startVertexId.ifEmpty { vertices.first().id.toString() }
        val targetId = state.targetVertexId.ifEmpty { vertices.last().id.toString() }
        val startVertex = vertexMap[startId]
        val targetVertex = vertexMap[targetId]
        val startName = vertexName(startVertex)
        val targetName = vertexName(targetVertex)

        fun heuristic(v: SpatialVertex): Int {
            if (!aStarMode || targetVertex == null) return 0
            return when (state.mode) {
                SpatialMode.GRID_2D ->
                    abs(v.gridRow - targetVertex.gridRow) + abs(v.gridCol - targetVertex.gridCol)
                SpatialMode.FREE_GRAPH ->
                    (hypot(v.normX - targetVertex.normX, v.normY - targetVertex.normY) * 10).toInt()
            }
        }

        val heuristicMap = vertices
            .filter { !it.isObstacle }
            .associate { it.id.toString() to heuristic(it) }
            .toImmutableMap()

        // Build adjacency list honoring both edge weight and destination cell weight (for weighted swamps)
        val adjacency = mutableMapOf<String, MutableList<Pair<String, Int>>>()
        for (v in vertices) {
            adjacency[v.id.toString()] = mutableListOf()
        }
        for (edge in state.edges) {
            val fromStr = edge.fromId.toString()
            val toStr = edge.toId.toString()
            val fromV = vertexMap[fromStr]
            val toV = vertexMap[toStr]
            if (fromV != null && toV != null && !fromV.isObstacle && !toV.isObstacle) {
                val forwardCost = maxOf(edge.weight, toV.weight)
                adjacency[fromStr]?.add(Pair(toStr, forwardCost))
                if (!edge.isDirected) {
                    val reverseCost = maxOf(edge.weight, fromV.weight)
                    adjacency[toStr]?.add(Pair(fromStr, reverseCost))
                }
            }
        }

        val gScoreMap = mutableMapOf<String, Int>()
        val parentMap = mutableMapOf<String, String>()
        val visited = mutableSetOf<String>()
        val frontier = mutableSetOf<String>()

        // Deterministic PQ comparator (JC-45): fScore -> hScore -> gridRow -> gridCol -> vertexId
        val pq = PriorityQueue<PQNode>(
            compareBy<PQNode> { it.fScore }
                .thenBy { it.hScore }
                .thenBy { it.gridRow }
                .thenBy { it.gridCol }
                .thenBy { it.vertexId }
        )

        val startH = startVertex?.let { heuristic(it) } ?: 0
        gScoreMap[startId] = 0
        pq.add(
            PQNode(
                vertexId = startId,
                fScore = startH,
                hScore = startH,
                gScore = 0,
                gridRow = startVertex?.gridRow ?: 0,
                gridCol = startVertex?.gridCol ?: 0
            )
        )
        frontier.add(startId)

        val modeTitle = if (aStarMode) "A* (f = g + h)" else "DIJKSTRA (g ONLY)"

        // Line 1: Setup pathfinding
        accumulator.emitFrame(
            structureState = state.copy(
                frontierIds = persistentSetOf(startId),
                visitedIds = persistentSetOf(),
                distanceMap = persistentMapOf(startId to 0),
                heuristicMap = heuristicMap,
                shortestPathIds = persistentListOf()
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("mode", if (aStarMode) "A* Manhattan" else "Dijkstra", SemanticTone.FOCUS_VIOLET),
                VariableWatch("start", "$startName (g=0, h=$startH)", SemanticTone.FOCUS_VIOLET),
                VariableWatch("goal", targetName, SemanticTone.MUTATION_CORAL)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "$modeTitle · INIT",
                headline = "Push Start $startName (g=0, h=$startH, f=$startH) into Priority Queue",
                causalReason = if (aStarMode) {
                    "A* prioritizes f = g + h (Manhattan distance to $targetName), breaking f-ties by lower h, then row, then col."
                } else {
                    "Dijkstra expands uniformly by exact cost g (h = 0 everywhere), breaking g-ties by row, then col."
                }
            )
        )

        var targetFound = false

        while (pq.isNotEmpty() && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 4) {
            accumulator.incComparisons()
            val current = pq.poll()
            val currId = current.vertexId

            if (visited.contains(currId)) continue

            // Detect if another unvisited frontier entry tied on fScore
            val tiedPeer = pq.firstOrNull { !visited.contains(it.vertexId) && it.fScore == current.fScore && it.vertexId != currId }

            val currVertex = vertexMap[currId]
            val currName = vertexName(currVertex)

            val expandReason = if (tiedPeer != null) {
                val peerName = vertexName(vertexMap[tiedPeer.vertexId])
                if (aStarMode && current.hScore < tiedPeer.hScore) {
                    "Tie at f=${current.fScore} with $peerName: A* picks $currName because h=${current.hScore} < h=${tiedPeer.hScore} (closer to Goal)."
                } else {
                    "Tie at ${if (aStarMode) "f=${current.fScore}" else "g=${current.gScore}"} with $peerName: deterministic tie-breaker selects (${current.gridRow},${current.gridCol}) first."
                }
            } else {
                if (aStarMode) {
                    "$currName has the lowest f = ${current.gScore} + ${current.hScore} = ${current.fScore} in the open frontier."
                } else {
                    "$currName has the lowest known travel cost g = ${current.gScore} in the open frontier."
                }
            }

            // Line 2 (Pre-decision): Keep currId inside frontierIds (never pre-visited or pre-highlighted)
            accumulator.emitFrame(
                structureState = state.copy(
                    frontierIds = frontier.toImmutableSet(),
                    visitedIds = visited.toImmutableSet(),
                    distanceMap = gScoreMap.toImmutableMap(),
                    heuristicMap = heuristicMap,
                    shortestPathIds = persistentListOf()
                ),
                activeLineIndex = 2,
                variableWatches = listOf(
                    VariableWatch("frontier", frontier.size.toString(), SemanticTone.FOCUS_VIOLET),
                    VariableWatch("visited", visited.size.toString(), SemanticTone.NEUTRAL),
                    VariableWatch("metric", if (aStarMode) "f = g + h" else "g", SemanticTone.NEUTRAL)
                ),
                hapticCue = HapticCue.TICK,
                expectedUserAction = ExpectedAction.ExpandFrontierNode(currId),
                narrative = StepNarrative(
                    category = StepActionCategory.DEQUEUE_POP,
                    phaseTitle = "$modeTitle · FRONTIER (${frontier.size} OPEN)",
                    headline = "Evaluate open frontier (${frontier.size} candidate${if (frontier.size == 1) "" else "s"})",
                    causalReason = expandReason,
                    challengePrompt = "Which open frontier cell has minimum ${if (aStarMode) "f = g + h" else "cost g"}?",
                    challengeWrongHint = "$currName has minimum ${if (aStarMode) "f=${current.fScore} (h=${current.hScore})" else "g=${current.gScore}"}; break ties by h, row, col.",
                    canvasCallouts = persistentListOf(
                        CanvasCallout(
                            label = if (aStarMode) "${current.gScore}+${current.hScore}=${current.fScore}" else "g=${current.gScore}",
                            anchor = CalloutAnchor.NodeId(currId),
                            tone = SemanticTone.FOCUS_VIOLET
                        )
                    )
                )
            )

            frontier.remove(currId)
            visited.add(currId)

            // Post-pop expanded visual state (non-decision)
            if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 6) {
                accumulator.emitFrame(
                    structureState = state.copy(
                        frontierIds = frontier.toImmutableSet(),
                        visitedIds = visited.toImmutableSet(),
                        distanceMap = gScoreMap.toImmutableMap(),
                        heuristicMap = heuristicMap,
                        shortestPathIds = persistentListOf(currId)
                    ),
                    activeLineIndex = 2,
                    variableWatches = listOf(
                        VariableWatch("expand", currName, SemanticTone.FOCUS_VIOLET),
                        VariableWatch("g", current.gScore.toString(), SemanticTone.NEUTRAL),
                        VariableWatch("h", current.hScore.toString(), SemanticTone.NEUTRAL),
                        VariableWatch("f", current.fScore.toString(), SemanticTone.RESOLVED_MINT)
                    ),
                    hapticCue = HapticCue.NONE,
                    narrative = StepNarrative(
                        category = StepActionCategory.DEQUEUE_POP,
                        phaseTitle = "$modeTitle · EXPAND $currName",
                        headline = "Expanded $currName (${if (aStarMode) "${current.gScore}+${current.hScore}=${current.fScore}" else "g=${current.gScore}"})",
                        causalReason = expandReason,
                        canvasCallouts = persistentListOf(
                            CanvasCallout(
                                label = if (aStarMode) "${current.gScore}+${current.hScore}=${current.fScore}" else "g=${current.gScore}",
                                anchor = CalloutAnchor.NodeId(currId),
                                tone = SemanticTone.FOCUS_VIOLET
                            )
                        )
                    )
                )
            }

            if (currId == targetId) {
                targetFound = true
                break
            }

            val neighbors = adjacency[currId] ?: emptyList()
            for ((neighborId, stepCost) in neighbors) {
                val neighborVertex = vertexMap[neighborId] ?: continue
                if (neighborVertex.isObstacle) continue
                if (visited.contains(neighborId)) continue

                val tentativeG = current.gScore + stepCost
                val currentG = gScoreMap.getOrDefault(neighborId, Int.MAX_VALUE)

                if (tentativeG < currentG) {
                    accumulator.incMutations()
                    gScoreMap[neighborId] = tentativeG
                    parentMap[neighborId] = currId

                    val hScore = heuristic(neighborVertex)
                    val fScore = tentativeG + hScore
                    pq.add(
                        PQNode(
                            vertexId = neighborId,
                            fScore = fScore,
                            hScore = hScore,
                            gScore = tentativeG,
                            gridRow = neighborVertex.gridRow,
                            gridCol = neighborVertex.gridCol
                        )
                    )
                    frontier.add(neighborId)

                    // Line 5: Relax edge
                    if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 6) {
                        val nName = vertexName(neighborVertex)
                        val costNote = if (stepCost > 1) " (weighted terrain cost $stepCost)" else ""
                        accumulator.emitFrame(
                            structureState = state.copy(
                                frontierIds = frontier.toImmutableSet(),
                                visitedIds = visited.toImmutableSet(),
                                distanceMap = gScoreMap.toImmutableMap(),
                                heuristicMap = heuristicMap
                            ),
                            activeLineIndex = 5,
                            variableWatches = listOf(
                                VariableWatch("relax", "$currName -> $nName", SemanticTone.MUTATION_CORAL),
                                VariableWatch("g", tentativeG.toString(), SemanticTone.FOCUS_VIOLET),
                                VariableWatch("f", fScore.toString(), SemanticTone.RESOLVED_MINT)
                            ),
                            hapticCue = HapticCue.TICK,
                            narrative = StepNarrative(
                                category = StepActionCategory.RELAX_EDGE,
                                phaseTitle = "RELAX EDGE · $currName -> $nName",
                                headline = "Relax $nName: g=$tentativeG$costNote${if (aStarMode) ", f=$tentativeG+$hScore=$fScore" else ""}",
                                causalReason = "New path via $currName improves best known cost to $nName (${if (currentG == Int.MAX_VALUE) "inf" else currentG} -> $tentativeG)."
                            )
                        )
                    }
                }
            }
        }

        // Reconstruct path
        val path = mutableListOf<String>()
        if (targetFound) {
            var curr: String? = targetId
            while (curr != null) {
                path.add(0, curr)
                curr = if (curr == startId) null else parentMap[curr]
            }
        }

        val totalCost = if (targetFound) gScoreMap[targetId] ?: 0 else -1

        // Line 3 (found) or Line 6 (blocked): Final completion frame
        accumulator.emitFrame(
            structureState = state.copy(
                frontierIds = persistentSetOf(),
                visitedIds = visited.toImmutableSet(),
                distanceMap = gScoreMap.toImmutableMap(),
                heuristicMap = heuristicMap,
                shortestPathIds = path.toImmutableList()
            ),
            activeLineIndex = if (targetFound) 3 else 6,
            variables = mapOf(
                "totalCost" to totalCost.toString(),
                "pathLength" to path.size.toString(),
                "nodesVisited" to visited.size.toString()
            ),
            variableWatches = listOf(
                VariableWatch("status", if (targetFound) "Optimal Cost $totalCost" else "Blocked", if (targetFound) SemanticTone.RESOLVED_MINT else SemanticTone.MUTATION_CORAL),
                VariableWatch("pathNodes", path.size.toString(), SemanticTone.NEUTRAL),
                VariableWatch("visited", visited.size.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = if (targetFound) HapticCue.SUCCESS_LOCK else HapticCue.ERROR_BUZZ,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = if (targetFound) "$modeTitle · OPTIMAL PATH" else "$modeTitle · BLOCKED",
                headline = if (targetFound) {
                    "Optimal path $startName -> $targetName locked (cost=$totalCost, visited=${visited.size})"
                } else {
                    "Goal $targetName unreachable after visiting ${visited.size} cells"
                },
                causalReason = if (targetFound) {
                    "Non-negative weights${if (aStarMode) " and admissible Manhattan heuristic" else ""} guarantee cost $totalCost is globally optimal."
                } else {
                    "All reachable cells were expanded without reaching $targetName."
                }
            )
        )

        return accumulator.build()
    }
}
