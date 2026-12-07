package com.unravel.feature.sandbox

import app.cash.turbine.test
import com.unravel.core.database.dao.SkillNodeDao
import com.unravel.core.database.entity.SkillNodeEntity
import com.unravel.core.database.model.ActiveSessionPreferences
import com.unravel.core.database.repository.SessionRepository
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.CodeLanguageMode
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.VisualStructureState
import com.unravel.feature.sandbox.model.BuildGridTool
import com.unravel.feature.sandbox.model.SandboxIntent
import com.unravel.feature.sandbox.model.SandboxMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SandboxViewModelTest {

    private class FakeSessionRepository(
        initialSession: ActiveSessionPreferences = ActiveSessionPreferences()
    ) : SessionRepository {
        private val _flow = MutableStateFlow(initialSession)
        override val activeSessionFlow: StateFlow<ActiveSessionPreferences> = _flow.asStateFlow()
        override fun getActiveSession(): ActiveSessionPreferences = _flow.value
        override suspend fun saveActiveSession(session: ActiveSessionPreferences) {
            _flow.value = session
        }
        override suspend fun clearSession() {
            _flow.value = ActiveSessionPreferences()
        }
    }

    @Test
    @DisplayName("WP-26: Initial state is populated with valid frames and metadata")
    fun testInitialState() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            dispatcher = testDispatcher
        )

        val state = viewModel.uiState.value
        assertEquals(AlgorithmId.TWO_POINTERS, state.algorithmId)
        assertEquals(0, state.currentFrameIndex)
        assertTrue(state.totalFrames > 0, "totalFrames should be > 0")
        assertNotNull(state.currentFrame)
        assertFalse(state.isPlaying)
        assertEquals(1.0f, state.playbackSpeed)
        assertEquals(SandboxMode.PLAYBACK, state.sandboxMode)
        assertEquals(0, state.challengeStreak)
        assertFalse(state.rejectionPulse)
        assertTrue(state.codeSnippet.isNotBlank())
    }

    @Test
    @DisplayName("WP-26: StepForward and StepBackward cleanly navigate timeline frames")
    fun testStepForwardAndStepBackward() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            dispatcher = testDispatcher
        )

        viewModel.processIntent(SandboxIntent.StepForward)
        assertEquals(1, viewModel.uiState.value.currentFrameIndex)
        assertEquals(1, viewModel.uiState.value.currentFrame?.stepIndex)

        viewModel.processIntent(SandboxIntent.StepForward)
        assertEquals(2, viewModel.uiState.value.currentFrameIndex)

        viewModel.processIntent(SandboxIntent.StepBackward)
        assertEquals(1, viewModel.uiState.value.currentFrameIndex)

        viewModel.processIntent(SandboxIntent.StepBackward)
        assertEquals(0, viewModel.uiState.value.currentFrameIndex)

        // Clamping at zero
        viewModel.processIntent(SandboxIntent.StepBackward)
        assertEquals(0, viewModel.uiState.value.currentFrameIndex)
    }

    @Test
    @DisplayName("WP-26: SeekToStep provides instantaneous O(1) random-access scrubbing")
    fun testSeekToStep() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            dispatcher = testDispatcher
        )

        val targetStep = 5
        viewModel.processIntent(SandboxIntent.SeekToStep(targetStep))

        val state = viewModel.uiState.value
        assertEquals(targetStep, state.currentFrameIndex)
        assertEquals(targetStep, state.currentFrame?.stepIndex)
        assertFalse(state.isPlaying)
    }

    @Test
    @DisplayName("WP-26: Frame ticker advances timeline when playing and pauses on command")
    fun testPlayPauseTimeline() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            dispatcher = testDispatcher
        )

        viewModel.processIntent(SandboxIntent.Play)
        assertTrue(viewModel.uiState.value.isPlaying)

        // Advance by one tick interval (800ms)
        advanceTimeBy(SandboxViewModel.BASE_INTERVAL_MS + 50L)
        assertEquals(1, viewModel.uiState.value.currentFrameIndex)

        // Advance by another tick
        advanceTimeBy(SandboxViewModel.BASE_INTERVAL_MS)
        assertEquals(2, viewModel.uiState.value.currentFrameIndex)

        // Pause
        viewModel.processIntent(SandboxIntent.Pause)
        assertFalse(viewModel.uiState.value.isPlaying)

        // Time elapses while paused, index should NOT change
        advanceTimeBy(SandboxViewModel.BASE_INTERVAL_MS * 2)
        assertEquals(2, viewModel.uiState.value.currentFrameIndex)
    }

    @Test
    @DisplayName("WP-26: SetSpeed alters execution speed and ticker interval")
    fun testSetSpeed() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            dispatcher = testDispatcher
        )

        viewModel.processIntent(SandboxIntent.SetSpeed(2.0f))
        assertEquals(2.0f, viewModel.uiState.value.playbackSpeed)

        viewModel.processIntent(SandboxIntent.Play)
        // With 2x speed, interval is 400ms instead of 800ms
        advanceTimeBy(450L)
        assertEquals(1, viewModel.uiState.value.currentFrameIndex)
    }

    @Test
    @DisplayName("WP-26: Mode switching toggles between Playback, Direct Edit, and Challenge")
    fun testModeSwitching() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            dispatcher = testDispatcher
        )

        viewModel.processIntent(SandboxIntent.SetMode(SandboxMode.DIRECT_EDIT))
        assertEquals(SandboxMode.DIRECT_EDIT, viewModel.uiState.value.sandboxMode)

        viewModel.processIntent(SandboxIntent.SetMode(SandboxMode.CHALLENGE_BE_THE_ALGO))
        assertEquals(SandboxMode.CHALLENGE_BE_THE_ALGO, viewModel.uiState.value.sandboxMode)

        viewModel.processIntent(SandboxIntent.SetMode(SandboxMode.PLAYBACK))
        assertEquals(SandboxMode.PLAYBACK, viewModel.uiState.value.sandboxMode)
    }

    @Test
    @DisplayName("WP-26: Challenge validation increments streak on correct action and triggers error on invalid")
    fun testChallengeValidation() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            dispatcher = testDispatcher
        )
        viewModel.processIntent(SandboxIntent.SetMode(SandboxMode.CHALLENGE_BE_THE_ALGO))

        // Find a frame with an expected action
        val frameWithActionIndex = viewModel.uiState.value.frames.indexOfFirst { it.expectedUserAction != null }
        assertTrue(frameWithActionIndex >= 0, "Curriculum should have frames with expectedUserAction")
        viewModel.processIntent(SandboxIntent.SeekToStep(frameWithActionIndex))

        val expected = viewModel.uiState.value.currentFrame?.expectedUserAction
        assertNotNull(expected)

        // 1. Submit invalid action
        val wrongAction = ExpectedAction.SwapIndices(999, 998)
        viewModel.processIntent(SandboxIntent.SubmitChallengeAction(wrongAction))
        assertEquals(0, viewModel.uiState.value.challengeStreak)
        assertTrue(viewModel.uiState.value.rejectionPulse)

        // Advance time to let rejection pulse decay
        advanceTimeBy(SandboxViewModel.REJECTION_PULSE_DURATION_MS + 50L)
        assertFalse(viewModel.uiState.value.rejectionPulse)

        // 2. Submit valid action
        viewModel.processIntent(SandboxIntent.SubmitChallengeAction(expected!!))
        assertEquals(1, viewModel.uiState.value.challengeStreak)
        assertFalse(viewModel.uiState.value.rejectionPulse)
    }

    @Test
    @DisplayName("WP-26: Lifecycle onPause persists session checkpoint to SessionRepository")
    fun testLifecycleSessionPersistence() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val fakeRepo = FakeSessionRepository()
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            sessionRepository = fakeRepo,
            dispatcher = testDispatcher
        )

        viewModel.processIntent(SandboxIntent.SeekToStep(4))
        viewModel.processIntent(SandboxIntent.SetSpeed(2.0f))

        viewModel.onLifecyclePause()
        advanceUntilIdle()

        val saved = fakeRepo.getActiveSession()
        assertEquals(AlgorithmId.TWO_POINTERS.id, saved.algorithmId)
        assertEquals(4, saved.stepIndex)
        assertEquals(2.0f, saved.playbackSpeed)
    }

    @Test
    @DisplayName("WP-26: Resume active session on init if matching saved session exists")
    fun testResumeSessionOnInit() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val fakeRepo = FakeSessionRepository(
            ActiveSessionPreferences(
                algorithmId = AlgorithmId.TWO_POINTERS.id,
                stepIndex = 3,
                playbackSpeed = 1.5f,
                timestampEpochMs = 12345L
            )
        )

        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            sessionRepository = fakeRepo,
            dispatcher = testDispatcher
        )

        val state = viewModel.uiState.value
        assertEquals(3, state.currentFrameIndex)
        assertEquals(1.5f, state.playbackSpeed)
        assertEquals(3, state.currentFrame?.stepIndex)
    }

    @Test
    @DisplayName("WP-45: DirectEditArrayValue dynamically updates bar value and regenerates frames")
    fun testDirectEditArrayValue() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BUBBLE_SORT,
            dispatcher = testDispatcher
        )

        viewModel.processIntent(SandboxIntent.SetMode(SandboxMode.DIRECT_EDIT))
        assertEquals(SandboxMode.DIRECT_EDIT, viewModel.uiState.value.sandboxMode)

        // Modify index 0 to value 88
        viewModel.processIntent(SandboxIntent.DirectEditArrayValue(index = 0, newValue = 88))
        val state = viewModel.uiState.value
        val structure = state.currentFrame?.structureState as VisualStructureState.ArrayState
        assertEquals(88, structure.items[0].value)
        assertEquals(0, state.currentFrameIndex)
        assertTrue(state.totalFrames > 0)
    }

    @Test
    @DisplayName("WP-45: DirectEditSwap interactively swaps two elements and regenerates frames")
    fun testDirectEditSwap() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BUBBLE_SORT,
            dispatcher = testDispatcher
        )

        viewModel.processIntent(SandboxIntent.SetMode(SandboxMode.DIRECT_EDIT))

        val initialStructure = viewModel.uiState.value.currentFrame?.structureState as VisualStructureState.ArrayState
        val val0 = initialStructure.items[0].value
        val val1 = initialStructure.items[1].value

        viewModel.processIntent(SandboxIntent.DirectEditSwap(indexA = 0, indexB = 1))
        val postSwapStructure = viewModel.uiState.value.currentFrame?.structureState as VisualStructureState.ArrayState
        assertEquals(val1, postSwapStructure.items[0].value)
        assertEquals(val0, postSwapStructure.items[1].value)
        assertEquals(0, viewModel.uiState.value.currentFrameIndex)
    }

    @Test
    @DisplayName("WP-46: ToggleGridObstacle toggles wall obstacle and regenerates pathfinding sequence")
    fun testToggleGridObstacle() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.GRAPH_BFS_DFS,
            dispatcher = testDispatcher
        )

        viewModel.processIntent(SandboxIntent.SetMode(SandboxMode.DIRECT_EDIT))

        // In 3x4 grid: cell (1, 1) was initially an obstacle
        val initialStructure = viewModel.uiState.value.currentFrame?.structureState as VisualStructureState.SpatialGridGraphState
        val cell11Initial = initialStructure.vertices.first { it.gridRow == 1 && it.gridCol == 1 }
        assertTrue(cell11Initial.isObstacle)

        // Toggle obstacle off at (1, 1)
        viewModel.processIntent(SandboxIntent.ToggleGridObstacle(row = 1, col = 1))
        val postToggleStructure = viewModel.uiState.value.currentFrame?.structureState as VisualStructureState.SpatialGridGraphState
        val cell11Post = postToggleStructure.vertices.first { it.gridRow == 1 && it.gridCol == 1 }
        assertFalse(cell11Post.isObstacle)
        assertEquals(0, viewModel.uiState.value.currentFrameIndex)
        assertTrue(viewModel.uiState.value.totalFrames > 0)
    }

    @Test
    @DisplayName("WP-70: Variant switching, dual code language toggle, and persistence")
    fun testVariantAndCodeLanguagePersistence() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val fakeRepo = FakeSessionRepository()
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.GRAPH_BFS_DFS,
            sessionRepository = fakeRepo,
            dispatcher = testDispatcher
        )

        assertEquals("bfs_wavefront", viewModel.uiState.value.activeVariantId)
        assertEquals(CodeLanguageMode.PLAIN_LOGIC, viewModel.uiState.value.codeLanguageMode)

        viewModel.processIntent(SandboxIntent.SelectVariant("dfs_backtrack"))
        viewModel.processIntent(SandboxIntent.SetCodeLanguageMode(CodeLanguageMode.KOTLIN))
        advanceUntilIdle()

        assertEquals("dfs_backtrack", viewModel.uiState.value.activeVariantId)
        assertEquals(CodeLanguageMode.KOTLIN, viewModel.uiState.value.codeLanguageMode)
        assertEquals("dfs_backtrack", fakeRepo.getActiveSession().selectedVariantId)
        assertEquals("KOTLIN", fakeRepo.getActiveSession().codeLanguageMode)
    }

    @Test
    @DisplayName("WP-70: PREDICT mode auto-advances past passive frames and tracks diagnostic errors + hint reveal")
    fun testPredictAutoAdvanceAndDiagnostics() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.TWO_POINTERS,
            dispatcher = testDispatcher
        )

        // Frame 0 is SETUP (expectedUserAction == null)
        assertEquals(null, viewModel.uiState.value.currentFrame?.expectedUserAction)

        viewModel.processIntent(SandboxIntent.SetMode(SandboxMode.CHALLENGE_BE_THE_ALGO))
        advanceTimeBy(SandboxViewModel.PREDICT_AUTO_ADVANCE_MS * 4)

        // Auto-advanced cleanly onto the first decision checkpoint
        assertNotNull(viewModel.uiState.value.currentFrame?.expectedUserAction)

        // Two consecutive misses populate lastDiagnosticError and allow RevealPredictHint
        viewModel.processIntent(SandboxIntent.SubmitChallengeAction(ExpectedAction.SwapIndices(99, 98)))
        assertEquals(1, viewModel.uiState.value.consecutiveMissesOnFrame)
        assertNotNull(viewModel.uiState.value.lastDiagnosticError)

        viewModel.processIntent(SandboxIntent.SubmitChallengeAction(ExpectedAction.SwapIndices(99, 98)))
        assertEquals(2, viewModel.uiState.value.consecutiveMissesOnFrame)
        viewModel.processIntent(SandboxIntent.RevealPredictHint)
        assertTrue(viewModel.uiState.value.isHintRevealed)
    }

    @Test
    @DisplayName("WP-70: Blueprint auto-open, dismissal persistence, and guided LEARN completion")
    fun testBlueprintAutoOpenAndGuidedLearnPersistence() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val initialNode = SkillNodeEntity(
            id = AlgorithmId.BINARY_SEARCH.id,
            title = "Binary Search",
            category = "ARRAY_POINTER",
            clusterIndex = 1,
            prerequisiteIds = emptyList(),
            masteryState = "UNEXPLORED",
            isUnlocked = true,
            hasSeenConceptBlueprint = false,
            hasCompletedGuidedLearn = false
        )
        val fakeDao = object : SkillNodeDao {
            private val map = mutableMapOf(initialNode.id to initialNode)
            private val flow = MutableStateFlow(listOf(initialNode))
            override fun getAllSkillNodes(): Flow<List<SkillNodeEntity>> = flow
            override suspend fun getSkillNodeById(id: String): SkillNodeEntity? = map[id]
            override suspend fun updateMasteryState(id: String, masteryState: String) {
                map[id]?.let { map[id] = it.copy(masteryState = masteryState) }
            }
            override suspend fun updateUnlockedState(id: String, isUnlocked: Boolean) {
                map[id]?.let { map[id] = it.copy(isUnlocked = isUnlocked) }
            }
            override suspend fun insertSkillNodes(nodes: List<SkillNodeEntity>) { nodes.forEach { map[it.id] = it } }
            override suspend fun insertSkillNode(node: SkillNodeEntity) { map[node.id] = node }
            override suspend fun getSkillNodeCount(): Int = map.size
        }

        val viewModel = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BINARY_SEARCH,
            dispatcher = testDispatcher,
            skillNodeDao = fakeDao
        )
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isConceptSheetVisible, "Unseen blueprint must auto-open")

        viewModel.processIntent(SandboxIntent.DismissConceptSheet)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isConceptSheetVisible)
        assertTrue(fakeDao.getSkillNodeById(AlgorithmId.BINARY_SEARCH.id)!!.hasSeenConceptBlueprint)

        // Reaching final frame in LEARN mode marks guided learn completed and elevates UNEXPLORED -> TINKERED
        viewModel.processIntent(SandboxIntent.SeekToStep(viewModel.uiState.value.totalFrames - 1))
        advanceUntilIdle()
        val updated = fakeDao.getSkillNodeById(AlgorithmId.BINARY_SEARCH.id)!!
        assertTrue(updated.hasCompletedGuidedLearn)
        assertEquals("TINKERED", updated.masteryState)
    }

    @Test
    @DisplayName("WP-70: BUILD mutators work across all 4 categories and CommitBuildAndUnravel returns to LEARN")
    fun testAllFourBuildMutatorsAndCommit() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)

        // 1. Array add/remove/target
        val arrayVm = SandboxViewModel(AlgorithmId.BINARY_SEARCH, dispatcher = testDispatcher)
        arrayVm.processIntent(SandboxIntent.SetMode(SandboxMode.DIRECT_EDIT))
        val initSize = (arrayVm.uiState.value.currentFrame!!.structureState as VisualStructureState.ArrayState).items.size
        arrayVm.processIntent(SandboxIntent.DirectEditAddArrayElement)
        assertEquals(initSize + 1, (arrayVm.uiState.value.currentFrame!!.structureState as VisualStructureState.ArrayState).items.size)
        arrayVm.processIntent(SandboxIntent.DirectEditRemoveArrayElement)
        assertEquals(initSize, (arrayVm.uiState.value.currentFrame!!.structureState as VisualStructureState.ArrayState).items.size)
        arrayVm.processIntent(SandboxIntent.DirectEditAdjustTarget(5))
        arrayVm.processIntent(SandboxIntent.CommitBuildAndUnravel)
        assertEquals(SandboxMode.PLAYBACK, arrayVm.uiState.value.sandboxMode)

        // 2. Tree insert
        val treeVm = SandboxViewModel(AlgorithmId.BST_OPERATIONS, dispatcher = testDispatcher)
        treeVm.processIntent(SandboxIntent.DirectEditInsertTreeNode(45))
        assertTrue(treeVm.uiState.value.totalFrames > 0)

        // 3. Linked push/pop
        val linkedVm = SandboxViewModel(AlgorithmId.LINKED_LIST_REVERSAL, dispatcher = testDispatcher)
        val initNodes = (linkedVm.uiState.value.currentFrame!!.structureState as VisualStructureState.LinkedNodeState).nodes.size
        linkedVm.processIntent(SandboxIntent.DirectEditPushLinkedNode(77))
        assertEquals(initNodes + 1, (linkedVm.uiState.value.currentFrame!!.structureState as VisualStructureState.LinkedNodeState).nodes.size)
        linkedVm.processIntent(SandboxIntent.DirectEditPopLinkedNode)
        assertEquals(initNodes, (linkedVm.uiState.value.currentFrame!!.structureState as VisualStructureState.LinkedNodeState).nodes.size)

        // 4. Grid weighted terrain paint
        val gridVm = SandboxViewModel(AlgorithmId.DIJKSTRA_ASTAR, dispatcher = testDispatcher)
        gridVm.processIntent(SandboxIntent.SelectBuildGridTool(BuildGridTool.WEIGHT_3X))
        gridVm.processIntent(SandboxIntent.DirectEditGridCell(0, 1))
        val gridState = gridVm.uiState.value.currentFrame!!.structureState as VisualStructureState.SpatialGridGraphState
        assertEquals(3, gridState.vertices.first { it.gridRow == 0 && it.gridCol == 1 }.weight)
    }

    @Test
    @DisplayName("WP-85: Completing PREDICT with >= 80% sync promotes node to MASTERED in SkillNodeDao")
    fun testPredictMasteryPromotionPersistsToRoom() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val initialNode = SkillNodeEntity(
            id = AlgorithmId.BINARY_SEARCH.id,
            title = "Binary Search",
            category = "ARRAY_POINTER",
            clusterIndex = 1,
            prerequisiteIds = emptyList(),
            masteryState = "UNEXPLORED",
            isUnlocked = true,
            hasSeenConceptBlueprint = true,
            hasCompletedGuidedLearn = false
        )
        val fakeDao = object : SkillNodeDao {
            private val map = mutableMapOf(initialNode.id to initialNode)
            private val flow = MutableStateFlow(listOf(initialNode))
            override fun getAllSkillNodes(): Flow<List<SkillNodeEntity>> = flow
            override suspend fun getSkillNodeById(id: String): SkillNodeEntity? = map[id]
            override suspend fun updateMasteryState(id: String, masteryState: String) {
                map[id]?.let { map[id] = it.copy(masteryState = masteryState) }
            }
            override suspend fun updateUnlockedState(id: String, isUnlocked: Boolean) {
                map[id]?.let { map[id] = it.copy(isUnlocked = isUnlocked) }
            }
            override suspend fun insertSkillNodes(nodes: List<SkillNodeEntity>) { nodes.forEach { map[it.id] = it } }
            override suspend fun insertSkillNode(node: SkillNodeEntity) { map[node.id] = node }
            override suspend fun getSkillNodeCount(): Int = map.size
        }

        val vm = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BINARY_SEARCH,
            dispatcher = testDispatcher,
            skillNodeDao = fakeDao
        )
        vm.processIntent(SandboxIntent.SetMode(SandboxMode.CHALLENGE_BE_THE_ALGO))

        // Solve every decision checkpoint cleanly (100% sync >= 80%)
        val frames = vm.uiState.value.frames
        for (idx in frames.indices) {
            val expected = frames[idx].expectedUserAction ?: continue
            vm.processIntent(SandboxIntent.SeekToStep(idx))
            vm.processIntent(SandboxIntent.SubmitChallengeAction(expected))
        }
        advanceUntilIdle()

        val updated = fakeDao.getSkillNodeById(AlgorithmId.BINARY_SEARCH.id)
        assertEquals("MASTERED", updated?.masteryState, "Completing PREDICT with >= 80% sync must promote to MASTERED")
        assertTrue(updated?.hasCompletedGuidedLearn == true)
    }

    @Test
    @DisplayName("WP-85: Completing PREDICT with < 80% sync marks TINKERED without promoting to MASTERED or downgrading MASTERED")
    fun testPredictBelow80PercentMarksTinkeredWithoutDowngradingMastered() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val initialNode = SkillNodeEntity(
            id = AlgorithmId.BINARY_SEARCH.id,
            title = "Binary Search",
            category = "ARRAY_POINTER",
            clusterIndex = 1,
            prerequisiteIds = emptyList(),
            masteryState = "UNEXPLORED",
            isUnlocked = true,
            hasSeenConceptBlueprint = true,
            hasCompletedGuidedLearn = false
        )
        val fakeDao = object : SkillNodeDao {
            private val map = mutableMapOf(initialNode.id to initialNode)
            private val flow = MutableStateFlow(listOf(initialNode))
            override fun getAllSkillNodes(): Flow<List<SkillNodeEntity>> = flow
            override suspend fun getSkillNodeById(id: String): SkillNodeEntity? = map[id]
            override suspend fun updateMasteryState(id: String, masteryState: String) {
                map[id]?.let { map[id] = it.copy(masteryState = masteryState) }
            }
            override suspend fun updateUnlockedState(id: String, isUnlocked: Boolean) {
                map[id]?.let { map[id] = it.copy(isUnlocked = isUnlocked) }
            }
            override suspend fun insertSkillNodes(nodes: List<SkillNodeEntity>) { nodes.forEach { map[it.id] = it } }
            override suspend fun insertSkillNode(node: SkillNodeEntity) { map[node.id] = node }
            override suspend fun getSkillNodeCount(): Int = map.size
        }

        val vm = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BINARY_SEARCH,
            dispatcher = testDispatcher,
            skillNodeDao = fakeDao
        )
        vm.processIntent(SandboxIntent.SetMode(SandboxMode.CHALLENGE_BE_THE_ALGO))

        val frames = vm.uiState.value.frames
        val firstDecisionIdx = frames.indexOfFirst { it.expectedUserAction != null }
        vm.processIntent(SandboxIntent.SeekToStep(firstDecisionIdx))
        // Inject 5 wrong attempts so sync drops well below 80%
        repeat(5) {
            vm.processIntent(SandboxIntent.SubmitChallengeAction(ExpectedAction.SwapIndices(99, 98)))
        }
        // Complete all checkpoints
        for (idx in frames.indices) {
            val expected = frames[idx].expectedUserAction ?: continue
            vm.processIntent(SandboxIntent.SeekToStep(idx))
            vm.processIntent(SandboxIntent.SubmitChallengeAction(expected))
        }
        advanceUntilIdle()

        val afterLowSync = fakeDao.getSkillNodeById(AlgorithmId.BINARY_SEARCH.id)
        assertEquals("TINKERED", afterLowSync?.masteryState, "Sub-80% PREDICT completion must promote UNEXPLORED -> TINKERED only")

        // Now mark MASTERED and verify another sub-80% run NEVER downgrades MASTERED
        fakeDao.updateMasteryState(AlgorithmId.BINARY_SEARCH.id, "MASTERED")
        vm.processIntent(SandboxIntent.SeekToStep(frames.indexOfLast { it.expectedUserAction != null }))
        vm.processIntent(SandboxIntent.SubmitChallengeAction(frames.last { it.expectedUserAction != null }.expectedUserAction!!))
        advanceUntilIdle()
        assertEquals("MASTERED", fakeDao.getSkillNodeById(AlgorithmId.BINARY_SEARCH.id)?.masteryState)
    }

    @Test
    @DisplayName("WP-85: resumeSession = false starts cleanly at step 0 while resumeSession = true restores saved step")
    fun testResumeSessionFlagControlsInitialStep() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val fakeRepo = FakeSessionRepository(
            ActiveSessionPreferences(
                algorithmId = AlgorithmId.BUBBLE_SORT.id,
                stepIndex = 12,
                playbackSpeed = 2.0f,
                codeLanguageMode = "KOTLIN"
            )
        )

        val freshVm = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BUBBLE_SORT,
            sessionRepository = fakeRepo,
            dispatcher = testDispatcher,
            resumeSession = false
        )
        assertEquals(0, freshVm.uiState.value.currentFrameIndex, "resumeSession = false must start at step 0")
        assertEquals(CodeLanguageMode.KOTLIN, freshVm.uiState.value.codeLanguageMode, "Global code language preference still restores")

        val resumedVm = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BUBBLE_SORT,
            sessionRepository = fakeRepo,
            dispatcher = testDispatcher,
            resumeSession = true
        )
        assertEquals(12, resumedVm.uiState.value.currentFrameIndex, "resumeSession = true must restore saved step 12")
    }
}
