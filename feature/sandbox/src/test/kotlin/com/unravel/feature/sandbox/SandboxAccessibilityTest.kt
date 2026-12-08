package com.unravel.feature.sandbox

import com.unravel.core.database.model.ActiveSessionPreferences
import com.unravel.core.database.repository.SessionRepository
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.feature.sandbox.model.SandboxIntent
import com.unravel.feature.sandbox.model.SandboxMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class SandboxAccessibilityTest {

    private class InMemorySessionRepository : SessionRepository {
        private val flow = MutableStateFlow(ActiveSessionPreferences())
        override val activeSessionFlow: StateFlow<ActiveSessionPreferences> = flow.asStateFlow()
        override fun getActiveSession(): ActiveSessionPreferences = flow.value
        override suspend fun saveActiveSession(session: ActiveSessionPreferences) {
            flow.value = session
        }
        override suspend fun clearSession() {
            flow.value = ActiveSessionPreferences()
        }
    }

    @Test
    @DisplayName("WP-97: [Aa] Quick-Settings sheet intents update SandboxUiState and persist to SessionRepository")
    fun testAccessibilityQuickSettingsSheetPersistsAllFourControls() {
        val repo = InMemorySessionRepository()
        val vm = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BUBBLE_SORT,
            sessionRepository = repo,
            dispatcher = Dispatchers.Unconfined,
            resumeSession = false
        )

        vm.processIntent(SandboxIntent.ToggleAccessibilitySheet(true))
        assertTrue(vm.uiState.value.isAccessibilitySheetVisible)

        vm.processIntent(SandboxIntent.SetExperienceLens(ExperienceLens.TECHNICAL_CODE))
        vm.processIntent(SandboxIntent.SetCalmMotionEnabled(true))
        vm.processIntent(SandboxIntent.SetColorBlindSymbolsEnabled(false))
        vm.processIntent(SandboxIntent.SetHapticsEnabled(false))

        val ui = vm.uiState.value
        assertEquals(ExperienceLens.TECHNICAL_CODE, ui.experienceLens)
        assertTrue(ui.calmMotionEnabled)
        assertFalse(ui.colorBlindSymbolsEnabled)
        assertFalse(ui.hapticsEnabled)

        val persisted = repo.getActiveSession()
        assertEquals("TECHNICAL_CODE", persisted.experienceLens)
        assertTrue(persisted.calmMotionEnabled)
        assertFalse(persisted.colorBlindSymbolsEnabled)
        assertFalse(persisted.hapticsEnabled)

        vm.processIntent(SandboxIntent.ToggleAccessibilitySheet(false))
        assertFalse(vm.uiState.value.isAccessibilitySheetVisible)
    }

    @Test
    @DisplayName("WP-97: TalkBack CustomAccessibilityActions expose actionable Try & Decide controls across all 4 canvas domains")
    fun testCustomAccessibilityActionsAcrossAllFourCanvasDomains() {
        val representativeAlgos = listOf(
            AlgorithmId.BUBBLE_SORT,
            AlgorithmId.LINKED_LIST_REVERSAL,
            AlgorithmId.BST_OPERATIONS,
            AlgorithmId.DIJKSTRA_ASTAR
        )

        for (algo in representativeAlgos) {
            val vm = SandboxViewModel(
                initialAlgorithmId = algo,
                dispatcher = Dispatchers.Unconfined,
                resumeSession = false
            )

            // Try mode exposes direct-edit custom actions that dispatch intents cleanly
            vm.processIntent(SandboxIntent.SetMode(SandboxMode.DIRECT_EDIT))
            val dispatched = mutableListOf<SandboxIntent>()
            val tryActions = buildSandboxCanvasCustomActions(vm.uiState.value) { dispatched += it }
            assertTrue(tryActions.isNotEmpty(), "$algo in Try mode must expose TalkBack customActions")
            tryActions.first().onTrigger()
            assertTrue(dispatched.isNotEmpty(), "$algo Try customAction must dispatch a SandboxIntent")

            // Decide mode exposes checkpoint choice actions whenever a checkpoint frame is active
            vm.processIntent(SandboxIntent.SetMode(SandboxMode.CHALLENGE_BE_THE_ALGO))
            val checkpointFrame = vm.uiState.value.frames.firstOrNull { it.expectedUserAction != null }
            if (checkpointFrame != null) {
                vm.processIntent(SandboxIntent.SeekToStep(checkpointFrame.stepIndex))
                val decideDispatched = mutableListOf<SandboxIntent>()
                val decideActions = buildSandboxCanvasCustomActions(vm.uiState.value) { decideDispatched += it }
                assertTrue(decideActions.isNotEmpty(), "$algo in Decide mode must expose TalkBack choice actions")
                decideActions.first().onTrigger()
                assertTrue(
                    decideDispatched.single() is SandboxIntent.SubmitChallengeAction,
                    "$algo Decide customAction must dispatch SubmitChallengeAction"
                )
            }
        }
    }
}
