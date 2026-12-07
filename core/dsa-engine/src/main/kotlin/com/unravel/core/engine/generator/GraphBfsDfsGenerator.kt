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

/**
 * Cluster 4: Graph BFS & DFS Traversal Sequence Generator.
 * Supports selectable sub-variants (`bfs_wavefront` vs `dfs_backtrack`),
 * deterministic clockwise cardinal tie-breaking (Up -> Right -> Down -> Left),
 * and full causal narratives.
 */
class GraphBfsDfsGenerator(
    val useDfs: Boolean = false
) : AlgorithmGenerator<VisualStructureState.SpatialGridGraphState> {

    override val algorithmId: AlgorithmId = AlgorithmId.GRAPH_BFS_DFS

    override fun generateFrames(initialState: VisualStructureState.SpatialGridGraphState): ImmutableList<AlgorithmFrame> =
        generateInternal(initialState, dfsMode = useDfs)

    override fun generateFrames(
        initialState: VisualStructureState.SpatialGridGraphState,
        variantId: String
    ): ImmutableList<AlgorithmFrame> {
        val dfsMode = when (variantId) {
            "dfs_backtrack" -> true
            "bfs_wavefront" -> false
            else -> useDfs
        }
        return generateInternal(initialState, dfsMode = dfsMode)
    }

    private fun vertexName(v: SpatialVertex?): String {
        if (v == null) return "?"
        return v.label.ifBlank { "(${v.gridRow},${v.gridCol})" }
    }

    private fun clockwiseRank(from: SpatialVertex?, to: SpatialVertex?): Int {
        if (from == null || to == null) return 4
        val dr = to.gridRow - from.gridRow
        val dc = to.gridCol - from.gridCol
        return when {
            dr < 0 && dc == 0 -> 0 // Up
            dr == 0 && dc > 0 -> 1 // Right
            dr > 0 && dc == 0 -> 2 // Down
            dr == 0 && dc < 0 -> 3 // Left
            else -> 4
        }
    }

    private fun generateInternal(
        initialState: VisualStructureState.SpatialGridGraphState,
        dfsMode: Boolean
    ): ImmutableList<AlgorithmFrame> {
        val state = if (initialState.vertices.isNotEmpty()) {
            initialState
        } else {
            GraphLayoutEngine.layoutGrid(
                rows = 4,
                cols = 5,
                obstacles = setOf(Pair(1, 2), Pair(2, 2), Pair(3, 2))
            )
        }

        val accumulator = FrameAccumulator(algorithmId)
        val vertices = state.vertices
        val vertexMap = vertices.associateBy { it.id.toString() }

        val startId = state.startVertexId.ifEmpty { vertices.first().id.toString() }
        val targetId = state.targetVertexId.ifEmpty { vertices.last().id.toString() }
        val startName = vertexName(vertexMap[startId])
        val targetName = vertexName(vertexMap[targetId])

        // Build adjacency list and sort deterministically clockwise: Up -> Right -> Down -> Left
        val adjacency = mutableMapOf<String, MutableList<String>>()
        for (v in vertices) {
            adjacency[v.id.toString()] = mutableListOf()
        }
        for (edge in state.edges) {
            val fromStr = edge.fromId.toString()
            val toStr = edge.toId.toString()
            val fromV = vertexMap[fromStr]
            val toV = vertexMap[toStr]
            if (fromV != null && toV != null && !fromV.isObstacle && !toV.isObstacle) {
                adjacency[fromStr]?.add(toStr)
                if (!edge.isDirected) {
                    adjacency[toStr]?.add(fromStr)
                }
            }
        }
        for ((id, neighbors) in adjacency) {
            val origin = vertexMap[id]
            neighbors.sortWith(
                compareBy<String>(
                    { if (state.mode == SpatialMode.GRID_2D) clockwiseRank(origin, vertexMap[it]) else 0 },
                    { vertexMap[it]?.gridRow ?: 0 },
                    { vertexMap[it]?.gridCol ?: 0 },
                    { vertexMap[it]?.label ?: "" }
                )
            )
        }

        val hopDistances = mutableMapOf(startId to 0)
        val modeTitle = if (dfsMode) "DFS (STACK BACKTRACK)" else "BFS (QUEUE WAVEFRONT)"

        // Line 1: Setup graph traversal
        accumulator.emitFrame(
            structureState = state.copy(
                frontierIds = persistentSetOf(startId),
                visitedIds = persistentSetOf(),
                distanceMap = hopDistances.toImmutableMap(),
                shortestPathIds = persistentListOf()
            ),
            activeLineIndex = 1,
            variableWatches = listOf(
                VariableWatch("mode", if (dfsMode) "DFS" else "BFS", SemanticTone.FOCUS_VIOLET),
                VariableWatch("start", startName, SemanticTone.FOCUS_VIOLET),
                VariableWatch("goal", targetName, SemanticTone.MUTATION_CORAL)
            ),
            hapticCue = HapticCue.TICK,
            narrative = StepNarrative(
                category = StepActionCategory.SETUP,
                phaseTitle = "$modeTitle · INIT",
                headline = "Seed ${if (dfsMode) "Stack" else "Queue"} with Start $startName toward Goal $targetName",
                causalReason = if (dfsMode) {
                    "DFS pops the most recent neighbor (LIFO), plunging down corridors before backtracking; clockwise order Up->Right->Down->Left."
                } else {
                    "BFS dequeues oldest frontier cells (FIFO), expanding in equal-hop rings to guarantee shortest path; clockwise order Up->Right->Down->Left."
                }
            )
        )

        val visited = mutableSetOf<String>()
        val parentMap = mutableMapOf<String, String>()
        var targetFound = false

        if (!dfsMode) {
            val queue = ArrayDeque<String>()
            val frontier = mutableSetOf<String>()
            queue.add(startId)
            frontier.add(startId)

            while (queue.isNotEmpty() && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 4) {
                accumulator.incComparisons()
                val currId = queue.removeFirst()

                val currVertex = vertexMap[currId]
                val currLabel = vertexName(currVertex)
                val currDist = hopDistances[currId] ?: 0

                // Line 2 (Pre-decision): Keep currId in frontierIds before moving to visitedIds
                accumulator.emitFrame(
                    structureState = state.copy(
                        frontierIds = frontier.toImmutableSet(),
                        visitedIds = visited.toImmutableSet(),
                        distanceMap = hopDistances.toImmutableMap(),
                        shortestPathIds = persistentListOf()
                    ),
                    activeLineIndex = 2,
                    variableWatches = listOf(
                        VariableWatch("frontier", frontier.size.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("layer", "d=$currDist", SemanticTone.NEUTRAL),
                        VariableWatch("visited", visited.size.toString(), SemanticTone.NEUTRAL)
                    ),
                    hapticCue = HapticCue.TICK,
                    expectedUserAction = ExpectedAction.ExpandFrontierNode(currId),
                    narrative = StepNarrative(
                        category = StepActionCategory.DEQUEUE_POP,
                        phaseTitle = "BFS · LAYER d=$currDist",
                        headline = "Evaluate BFS Queue front (hop distance $currDist)",
                        causalReason = "FIFO queue expands all distance-$currDist cells before any distance-${currDist + 1} cell.",
                        challengePrompt = "Which frontier cell is at the front of the BFS Queue (distance $currDist)?",
                        challengeWrongHint = "BFS expands the earliest enqueued cell $currLabel (clockwise Up->Right->Down->Left).",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("d=$currDist", CalloutAnchor.NodeId(currId), SemanticTone.FOCUS_VIOLET)
                        )
                    )
                )

                frontier.remove(currId)
                visited.add(currId)

                // Post-dequeue expanded visual state (non-decision)
                if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 6) {
                    accumulator.emitFrame(
                        structureState = state.copy(
                            frontierIds = frontier.toImmutableSet(),
                            visitedIds = visited.toImmutableSet(),
                            distanceMap = hopDistances.toImmutableMap(),
                            shortestPathIds = persistentListOf(currId)
                        ),
                        activeLineIndex = 2,
                        variableWatches = listOf(
                            VariableWatch("dequeue", "$currLabel (d=$currDist)", SemanticTone.FOCUS_VIOLET),
                            VariableWatch("queue", queue.size.toString(), SemanticTone.NEUTRAL),
                            VariableWatch("visited", visited.size.toString(), SemanticTone.NEUTRAL)
                        ),
                        hapticCue = HapticCue.NONE,
                        narrative = StepNarrative(
                            category = StepActionCategory.DEQUEUE_POP,
                            phaseTitle = "BFS · EXPAND $currLabel",
                            headline = "Dequeued $currLabel (hop distance $currDist) from Queue front",
                            causalReason = "FIFO queue expands all distance-$currDist cells before any distance-${currDist + 1} cell.",
                            canvasCallouts = persistentListOf(
                                CanvasCallout("d=$currDist", CalloutAnchor.NodeId(currId), SemanticTone.FOCUS_VIOLET)
                            )
                        )
                    )
                }

                if (currId == targetId) {
                    targetFound = true
                    break
                }

                val neighbors = adjacency[currId] ?: emptyList()
                for (neighborId in neighbors) {
                    val neighborVertex = vertexMap[neighborId] ?: continue
                    if (neighborVertex.isObstacle) continue

                    if (!visited.contains(neighborId) && !frontier.contains(neighborId)) {
                        accumulator.incMutations()
                        parentMap[neighborId] = currId
                        hopDistances[neighborId] = currDist + 1
                        frontier.add(neighborId)
                        queue.add(neighborId)

                        // Line 5: Enqueue unvisited neighbor
                        if (accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 6) {
                            val nLabel = vertexName(neighborVertex)
                            accumulator.emitFrame(
                                structureState = state.copy(
                                    frontierIds = frontier.toImmutableSet(),
                                    visitedIds = visited.toImmutableSet(),
                                    distanceMap = hopDistances.toImmutableMap()
                                ),
                                activeLineIndex = 5,
                                variableWatches = listOf(
                                    VariableWatch("enqueue", "$nLabel (d=${currDist + 1})", SemanticTone.FOCUS_VIOLET),
                                    VariableWatch("from", currLabel, SemanticTone.NEUTRAL)
                                ),
                                hapticCue = HapticCue.TICK,
                                narrative = StepNarrative(
                                    category = StepActionCategory.ENQUEUE_PUSH,
                                    phaseTitle = "BFS · ENQUEUE CLOCKWISE",
                                    headline = "Enqueue neighbor $nLabel at distance ${currDist + 1}",
                                    causalReason = "Inspecting neighbors clockwise (Up -> Right -> Down -> Left) breaks equal-distance ties deterministically."
                                )
                            )
                        }
                    }
                }
            }
        } else {
            val stack = ArrayDeque<String>()
            val frontier = mutableSetOf<String>()
            stack.add(startId)
            frontier.add(startId)

            while (stack.isNotEmpty() && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 4) {
                accumulator.incComparisons()
                val currId = stack.removeLast()

                if (visited.contains(currId)) {
                    frontier.remove(currId)
                    continue
                }
                val currVertex = vertexMap[currId]
                val currLabel = vertexName(currVertex)
                val currDist = hopDistances[currId] ?: 0

                accumulator.updateMaxDepth(stack.size + 1)

                // Line 2 (Pre-decision): Keep currId in frontierIds before popping to visitedIds
                accumulator.emitFrame(
                    structureState = state.copy(
                        frontierIds = frontier.toImmutableSet(),
                        visitedIds = visited.toImmutableSet(),
                        distanceMap = hopDistances.toImmutableMap(),
                        shortestPathIds = persistentListOf()
                    ),
                    activeLineIndex = 2,
                    variableWatches = listOf(
                        VariableWatch("frontier", frontier.size.toString(), SemanticTone.FOCUS_VIOLET),
                        VariableWatch("stackSize", (stack.size + 1).toString(), SemanticTone.NEUTRAL),
                        VariableWatch("visited", visited.size.toString(), SemanticTone.NEUTRAL)
                    ),
                    hapticCue = HapticCue.TICK,
                    expectedUserAction = ExpectedAction.ExpandFrontierNode(currId),
                    narrative = StepNarrative(
                        category = StepActionCategory.DEQUEUE_POP,
                        phaseTitle = "DFS · STACK DEPTH ${stack.size + 1}",
                        headline = "Evaluate DFS Stack top (${frontier.size} open)",
                        causalReason = "LIFO stack dives into the most recently pushed neighbor (clockwise Up->Right->Down->Left, so Left pops first).",
                        challengePrompt = "Which cell sits at the top of the DFS Stack for immediate exploration?",
                        challengeWrongHint = "DFS pops the most recently pushed unvisited cell ($currLabel) before backtracking.",
                        canvasCallouts = persistentListOf(
                            CanvasCallout("POP $currLabel", CalloutAnchor.NodeId(currId), SemanticTone.FOCUS_VIOLET)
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
                            distanceMap = hopDistances.toImmutableMap(),
                            shortestPathIds = persistentListOf(currId)
                        ),
                        activeLineIndex = 2,
                        variableWatches = listOf(
                            VariableWatch("pop", currLabel, SemanticTone.FOCUS_VIOLET),
                            VariableWatch("stackSize", stack.size.toString(), SemanticTone.NEUTRAL),
                            VariableWatch("visited", visited.size.toString(), SemanticTone.NEUTRAL)
                        ),
                        hapticCue = HapticCue.NONE,
                        narrative = StepNarrative(
                            category = StepActionCategory.DEQUEUE_POP,
                            phaseTitle = "DFS · EXPLORE DEPTH ${stack.size + 1}",
                            headline = "Popped $currLabel from Stack top (visited = ${visited.size})",
                            causalReason = "LIFO stack dives into the most recently pushed neighbor (clockwise Up->Right->Down->Left, so Left pops first).",
                            canvasCallouts = persistentListOf(
                                CanvasCallout("POP $currLabel", CalloutAnchor.NodeId(currId), SemanticTone.FOCUS_VIOLET)
                            )
                        )
                    )
                }

                if (currId == targetId) {
                    targetFound = true
                    break
                }

                val neighbors = adjacency[currId] ?: emptyList()
                var pushedAny = false
                for (neighborId in neighbors) {
                    val neighborVertex = vertexMap[neighborId] ?: continue
                    if (neighborVertex.isObstacle) continue
                    if (!visited.contains(neighborId)) {
                        accumulator.incMutations()
                        if (!parentMap.containsKey(neighborId)) {
                            parentMap[neighborId] = currId
                            hopDistances[neighborId] = currDist + 1
                        }
                        frontier.add(neighborId)
                        stack.add(neighborId)
                        pushedAny = true
                    }
                }
                if (!pushedAny && stack.isNotEmpty() && accumulator.frameCount < AlgorithmGenerator.MAX_FRAMES - 6) {
                    accumulator.emitFrame(
                        structureState = state.copy(
                            frontierIds = frontier.toImmutableSet(),
                            visitedIds = visited.toImmutableSet(),
                            distanceMap = hopDistances.toImmutableMap()
                        ),
                        activeLineIndex = 6,
                        variableWatches = listOf(
                            VariableWatch("deadEnd", currLabel, SemanticTone.MUTATION_CORAL),
                            VariableWatch("stackSize", stack.size.toString(), SemanticTone.NEUTRAL)
                        ),
                        hapticCue = HapticCue.TICK,
                        narrative = StepNarrative(
                            category = StepActionCategory.BACKTRACK,
                            phaseTitle = "DFS · BACKTRACK",
                            headline = "Dead end at $currLabel -> Backtrack to previous fork",
                            causalReason = "No unvisited open neighbors remain around $currLabel; popping the stack resumes the last unexplored branch."
                        )
                    )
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

        // Line 3 (found) or Line 6 (unreachable): Final completion frame
        accumulator.emitFrame(
            structureState = state.copy(
                frontierIds = persistentSetOf(),
                visitedIds = visited.toImmutableSet(),
                distanceMap = hopDistances.toImmutableMap(),
                shortestPathIds = path.toImmutableList()
            ),
            activeLineIndex = if (targetFound) 3 else 6,
            variableWatches = listOf(
                VariableWatch("status", if (targetFound) "Path (${path.size} nodes)" else "Blocked", if (targetFound) SemanticTone.RESOLVED_MINT else SemanticTone.MUTATION_CORAL),
                VariableWatch("visited", visited.size.toString(), SemanticTone.NEUTRAL)
            ),
            hapticCue = if (targetFound) HapticCue.SUCCESS_LOCK else HapticCue.ERROR_BUZZ,
            narrative = StepNarrative(
                category = StepActionCategory.TERMINATED,
                phaseTitle = if (targetFound) "$modeTitle · PATH LOCKED" else "$modeTitle · BLOCKED",
                headline = if (targetFound) {
                    "${if (dfsMode) "DFS" else "BFS"} reached $targetName in ${path.size} nodes (visited ${visited.size})"
                } else {
                    "Goal $targetName is unreachable (visited all ${visited.size} open cells)"
                },
                causalReason = if (targetFound) {
                    if (dfsMode) "DFS found a valid corridor path, though depth-first search does not guarantee minimum hops."
                    else "BFS wavefront expansion guarantees ${path.size - 1} hops is the fewest-step shortest path."
                } else {
                    "Obstacles completely partition Start $startName from Goal $targetName."
                }
            )
        )

        return accumulator.build()
    }
}
