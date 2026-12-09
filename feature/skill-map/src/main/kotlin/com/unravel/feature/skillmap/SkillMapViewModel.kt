package com.unravel.feature.skillmap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unravel.core.database.dao.SkillNodeDao
import com.unravel.core.database.entity.SkillNodeEntity
import com.unravel.core.database.repository.SessionRepository
import com.unravel.core.database.seed.CurriculumSeed
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.feature.skillmap.layout.SkillMapLayoutCoordinates
import com.unravel.feature.skillmap.model.LockedNodeToast
import com.unravel.feature.skillmap.model.MasteryState
import com.unravel.feature.skillmap.model.SkillMapIntent
import com.unravel.feature.skillmap.model.SkillMapUiState
import com.unravel.feature.skillmap.model.SkillNodeUiModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * MVI ViewModel for the interactive 2D DAG Skill Map.
 * Queries Room for curriculum nodes, resolves prerequisite unlock dependencies,
 * monitors Proto DataStore for active session resumption, onboarding, and Free Explore mode.
 */
class SkillMapViewModel(
    private val skillNodeDao: SkillNodeDao,
    private val sessionRepository: SessionRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SkillMapUiState(
            clusterBounds = SkillMapLayoutCoordinates.CLUSTER_BOUNDS,
            isLoading = true
        )
    )
    val uiState: StateFlow<SkillMapUiState> = _uiState.asStateFlow()

    private var hasEvaluatedInitialOnboarding = false

    init {
        observeGraphAndSession()
    }

    /**
     * Dispatches user or system intents into the Skill Map state machine.
     */
    fun processIntent(intent: SkillMapIntent) {
        when (intent) {
            is SkillMapIntent.SelectNode -> selectNode(intent.nodeId)
            SkillMapIntent.ClearSelection -> clearSelection()
            is SkillMapIntent.UpdateMasteryState -> updateMastery(intent.nodeId, intent.masteryState)
            SkillMapIntent.ClearActiveSession -> clearActiveSession()
            SkillMapIntent.RefreshGraph -> observeGraphAndSession()
            is SkillMapIntent.ShowOnboarding -> _uiState.update { it.copy(showOnboarding = intent.visible) }
            is SkillMapIntent.CompleteOnboarding -> completeOnboarding(intent.unlockAllNodes)
            is SkillMapIntent.ToggleFreeExploration -> toggleFreeExploration(intent.enabled)
            SkillMapIntent.DismissLockedNodeToast -> _uiState.update {
                it.copy(lockedNodeToast = null, pulsingLockedNodeId = null)
            }
            is SkillMapIntent.SetExperienceLens -> {
                _uiState.update { it.copy(experienceLens = intent.lens) }
                viewModelScope.launch(dispatcher) {
                    sessionRepository.setExperienceLens(intent.lens.name)
                }
            }
            is SkillMapIntent.SetCalmMotionEnabled -> {
                _uiState.update { it.copy(calmMotionEnabled = intent.enabled) }
                viewModelScope.launch(dispatcher) {
                    sessionRepository.setCalmMotionEnabled(intent.enabled)
                }
            }
            is SkillMapIntent.SetColorBlindSymbolsEnabled -> {
                _uiState.update { it.copy(colorBlindSymbolsEnabled = intent.enabled) }
                viewModelScope.launch(dispatcher) {
                    sessionRepository.setColorBlindSymbolsEnabled(intent.enabled)
                }
            }
            is SkillMapIntent.SetHapticsEnabled -> {
                _uiState.update { it.copy(hapticsEnabled = intent.enabled) }
                viewModelScope.launch(dispatcher) {
                    sessionRepository.setHapticsEnabled(intent.enabled)
                }
            }
            is SkillMapIntent.ToggleAccessibilitySheet -> {
                _uiState.update { it.copy(isAccessibilitySheetVisible = intent.visible) }
            }
        }
    }

    /**
     * Alias for [processIntent] adhering to standard MVI nomenclature.
     */
    fun onIntent(intent: SkillMapIntent) = processIntent(intent)

    private fun observeGraphAndSession() {
        viewModelScope.launch(dispatcher) {
            combine(
                skillNodeDao.getAllSkillNodes(),
                sessionRepository.activeSessionFlow
            ) { entities, session ->
                entities to session
            }.collect { (entities, session) ->
                val activeEntities = if (entities.isEmpty()) {
                    val seeded = CurriculumSeed.INITIAL_SKILL_NODES
                    skillNodeDao.insertSkillNodes(seeded)
                    seeded
                } else {
                    entities
                }

                val entityMap = activeEntities.associateBy { it.id }
                val freeExplore = session.freeExplorationUnlocked
                val lens = runCatching { ExperienceLens.valueOf(session.experienceLens) }
                    .getOrDefault(ExperienceLens.EVERYDAY)
                val localizedClusters = SkillMapLayoutCoordinates.CLUSTER_BOUNDS.map { cluster ->
                    cluster.copy(title = clusterTitleFor(cluster.clusterIndex, lens, cluster.title))
                }.toImmutableList()

                val uiNodes = activeEntities.map { entity ->
                    val naturalUnlocked = computeNaturalUnlocked(entity, entityMap)
                    val effectiveUnlocked = freeExplore || naturalUnlocked

                    // Synchronize natural unlock state back to Room without overwriting with temporary freeExplore
                    if (naturalUnlocked != entity.isUnlocked) {
                        launch(dispatcher) {
                            skillNodeDao.updateUnlockedState(entity.id, naturalUnlocked)
                        }
                    }

                    val coords = SkillMapLayoutCoordinates.NODE_COORDINATES[entity.id]
                    val x = coords?.first ?: 0f
                    val y = coords?.second ?: 0f

                    val algorithmId = AlgorithmId.entries.firstOrNull {
                        it.id.equals(entity.id, ignoreCase = true)
                    }
                    val blueprint = algorithmId?.let { AlgorithmBlueprintRegistry.getBlueprint(it) }
                    val humanBadge = formatHumanBadge(entity.category, algorithmId, lens)
                    val tagline = if (lens == ExperienceLens.EVERYDAY && blueprint?.everydaySubtitle?.isNotBlank() == true) {
                        blueprint.everydaySubtitle
                    } else {
                        blueprint?.tagline.orEmpty()
                    }

                    SkillNodeUiModel(
                        id = entity.id,
                        title = entity.title,
                        category = entity.category,
                        clusterIndex = entity.clusterIndex,
                        prerequisiteIds = entity.prerequisiteIds.toImmutableList(),
                        masteryState = entity.masteryState,
                        isUnlocked = effectiveUnlocked,
                        x = x,
                        y = y,
                        humanBadge = humanBadge,
                        tagline = tagline,
                        hasCompletedGuidedLearn = entity.hasCompletedGuidedLearn
                    )
                }

                val shouldAutoShowOnboarding = if (!hasEvaluatedInitialOnboarding) {
                    hasEvaluatedInitialOnboarding = true
                    !session.hasCompletedOnboarding
                } else {
                    _uiState.value.showOnboarding && !session.hasCompletedOnboarding
                }

                _uiState.update { state ->
                    state.copy(
                        nodes = uiNodes.toImmutableList(),
                        clusterBounds = localizedClusters,
                        activeSession = session.takeIf { it.algorithmId.isNotBlank() },
                        totalNodes = uiNodes.size,
                        masteredCount = uiNodes.count { it.masteryState == MasteryState.MASTERED },
                        unlockedCount = uiNodes.count { it.isUnlocked },
                        isLoading = false,
                        hasCompletedOnboarding = session.hasCompletedOnboarding,
                        showOnboarding = shouldAutoShowOnboarding,
                        freeExplorationUnlocked = freeExplore,
                        experienceLens = lens,
                        calmMotionEnabled = session.calmMotionEnabled,
                        colorBlindSymbolsEnabled = session.colorBlindSymbolsEnabled,
                        hapticsEnabled = session.hapticsEnabled
                    )
                }
            }
        }
    }

    private fun selectNode(nodeId: String) {
        val nodes = _uiState.value.nodes
        val node = nodes.find { it.id == nodeId }
        if (node != null && !node.isUnlocked) {
            val unmetPrereqId = node.prerequisiteIds.firstOrNull { prereqId ->
                val prereq = nodes.find { it.id == prereqId }
                prereq != null && prereq.masteryState == MasteryState.UNEXPLORED && !prereq.hasCompletedGuidedLearn
            } ?: node.prerequisiteIds.firstOrNull()

            val prereqTitle = unmetPrereqId?.let { id ->
                nodes.find { it.id == id }?.title
            } ?: "Cluster 01"

            val toast = if (unmetPrereqId != null) {
                LockedNodeToast(
                    lockedNodeId = node.id,
                    lockedNodeTitle = node.title,
                    prerequisiteId = unmetPrereqId,
                    prerequisiteTitle = prereqTitle
                )
            } else {
                null
            }

            _uiState.update {
                it.copy(
                    selectedNodeId = nodeId,
                    lockedNodeToast = toast,
                    pulsingLockedNodeId = nodeId
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedNodeId = nodeId,
                    lockedNodeToast = null,
                    pulsingLockedNodeId = null
                )
            }
        }
    }

    private fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedNodeId = null,
                lockedNodeToast = null,
                pulsingLockedNodeId = null
            )
        }
    }

    private fun updateMastery(nodeId: String, masteryState: String) {
        viewModelScope.launch(dispatcher) {
            skillNodeDao.updateMasteryState(nodeId, masteryState)
        }
    }

    private fun clearActiveSession() {
        viewModelScope.launch(dispatcher) {
            sessionRepository.clearSession()
        }
    }

    private fun completeOnboarding(unlockAllNodes: Boolean) {
        _uiState.update {
            it.copy(
                showOnboarding = false,
                hasCompletedOnboarding = true,
                freeExplorationUnlocked = if (unlockAllNodes) true else it.freeExplorationUnlocked
            )
        }
        viewModelScope.launch(dispatcher) {
            sessionRepository.setOnboardingCompleted(true)
            if (unlockAllNodes) {
                sessionRepository.setFreeExplorationUnlocked(true)
            }
        }
    }

    private fun toggleFreeExploration(enabled: Boolean) {
        _uiState.update {
            it.copy(
                freeExplorationUnlocked = enabled,
                lockedNodeToast = if (enabled) null else it.lockedNodeToast,
                pulsingLockedNodeId = if (enabled) null else it.pulsingLockedNodeId
            )
        }
        viewModelScope.launch(dispatcher) {
            sessionRepository.setFreeExplorationUnlocked(enabled)
        }
    }

    /**
     * Resolves natural unlock status (WP-78 / JC-49):
     * - Cluster roots and nodes with empty prerequisites are unlocked on fresh state.
     * - Downstream nodes unlock when all prerequisites reach either `TINKERED`
     *   (via guided LEARN completion or tinkering) or `MASTERED`.
     */
    private fun computeNaturalUnlocked(
        node: SkillNodeEntity,
        allNodesMap: Map<String, SkillNodeEntity>
    ): Boolean {
        if (node.isUnlocked) return true
        if (node.prerequisiteIds.isEmpty()) return true
        if (node.id in SkillMapLayoutCoordinates.CLUSTER_ROOT_IDS) return true

        return node.prerequisiteIds.all { prereqId ->
            val prereq = allNodesMap[prereqId]
            prereq != null && (
                prereq.masteryState == MasteryState.MASTERED ||
                    prereq.masteryState == MasteryState.TINKERED ||
                    prereq.hasCompletedGuidedLearn
                )
        }
    }

    companion object {
        fun clusterTitleFor(clusterIndex: Int, lens: ExperienceLens, fallback: String): String =
            if (lens == ExperienceLens.EVERYDAY) {
                when (clusterIndex) {
                    1 -> "Finding Things in a Line"
                    2 -> "Putting Things in Order"
                    3 -> "Chains & Waiting Lines"
                    4 -> "Decision Trees & Map Routes"
                    else -> fallback
                }
            } else {
                fallback
            }

        fun formatHumanBadge(rawCategory: String, algorithmId: AlgorithmId?, lens: ExperienceLens): String {
            if (lens == ExperienceLens.TECHNICAL_CODE) return formatHumanBadge(rawCategory, algorithmId)
            return when (algorithmId) {
                AlgorithmId.TWO_POINTERS -> "LIST · Two ends inward"
                AlgorithmId.SLIDING_WINDOW -> "LIST · Sliding frame"
                AlgorithmId.BINARY_SEARCH -> "LIST · Halves each step"
                AlgorithmId.BUBBLE_SORT -> "ORDER · Neighbor swaps"
                AlgorithmId.INSERTION_SORT -> "ORDER · Hand of cards"
                AlgorithmId.MERGE_SORT -> "ORDER · Split & merge"
                AlgorithmId.QUICK_SORT -> "ORDER · Divider split"
                AlgorithmId.LINKED_LIST_REVERSAL -> "CHAIN · Flip links"
                AlgorithmId.FLOYD_CYCLE -> "CHAIN · Loop finder"
                AlgorithmId.STACK_QUEUE_LIFO_FIFO -> "LINE · Stack & Queue"
                AlgorithmId.BST_OPERATIONS -> "TREE · Left/Right path"
                AlgorithmId.AVL_ROTATIONS -> "TREE · Self-balancing"
                AlgorithmId.GRAPH_BFS_DFS -> "MAP · Ripples vs Hallway"
                AlgorithmId.DIJKSTRA_ASTAR -> "MAP · Compass to goal"
                null -> formatHumanBadge(rawCategory, null)
            }
        }

        fun formatHumanBadge(rawCategory: String, algorithmId: AlgorithmId?): String {
            return when (algorithmId) {
                AlgorithmId.TWO_POINTERS -> "ARRAY · O(n)"
                AlgorithmId.SLIDING_WINDOW -> "ARRAY · O(n)"
                AlgorithmId.BINARY_SEARCH -> "ARRAY · O(log n)"
                AlgorithmId.BUBBLE_SORT -> "SORT · O(n²)"
                AlgorithmId.INSERTION_SORT -> "SORT · O(n²)"
                AlgorithmId.MERGE_SORT -> "SORT · O(n log n)"
                AlgorithmId.QUICK_SORT -> "SORT · O(n log n)"
                AlgorithmId.LINKED_LIST_REVERSAL -> "LINKED · O(n)"
                AlgorithmId.FLOYD_CYCLE -> "LINKED · O(n)"
                AlgorithmId.STACK_QUEUE_LIFO_FIFO -> "STACK · O(1)"
                AlgorithmId.BST_OPERATIONS -> "TREE · O(log n)"
                AlgorithmId.AVL_ROTATIONS -> "TREE · O(log n)"
                AlgorithmId.GRAPH_BFS_DFS -> "GRAPH · O(V+E)"
                AlgorithmId.DIJKSTRA_ASTAR -> "GRAPH · PATH"
                null -> when (rawCategory.uppercase()) {
                    "ARRAY_POINTER", "ARRAY" -> "ARRAY"
                    "SORTING", "SORT" -> "SORT"
                    "HIERARCHICAL_TREE", "TREE" -> "TREE"
                    "LINKED_STACK_QUEUE", "LINKED", "LINKED_LIST" -> "LINKED"
                    "SPATIAL_GRID_GRAPH", "GRAPH" -> "GRAPH"
                    else -> rawCategory.replace('_', ' ').uppercase()
                }
            }
        }
    }
}
