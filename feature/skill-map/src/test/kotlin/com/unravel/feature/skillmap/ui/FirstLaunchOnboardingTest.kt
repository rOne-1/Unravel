package com.unravel.feature.skillmap.ui

import com.unravel.core.database.dao.SkillNodeDao
import com.unravel.core.database.entity.SkillNodeEntity
import com.unravel.core.database.model.ActiveSessionPreferences
import com.unravel.core.database.repository.SessionRepository
import com.unravel.core.database.seed.CurriculumSeed
import com.unravel.feature.skillmap.SkillMapViewModel
import com.unravel.feature.skillmap.model.SkillMapIntent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirstLaunchOnboardingTest {

    private class FakeDao : SkillNodeDao {
        private val flow = MutableStateFlow(CurriculumSeed.INITIAL_SKILL_NODES)
        override fun getAllSkillNodes(): Flow<List<SkillNodeEntity>> = flow.asStateFlow()
        override suspend fun getSkillNodeById(id: String): SkillNodeEntity? = flow.value.find { it.id == id }
        override suspend fun updateMasteryState(id: String, masteryState: String) {
            flow.update { list -> list.map { if (it.id == id) it.copy(masteryState = masteryState) else it } }
        }
        override suspend fun updateUnlockedState(id: String, isUnlocked: Boolean) {
            flow.update { list -> list.map { if (it.id == id) it.copy(isUnlocked = isUnlocked) else it } }
        }
        override suspend fun insertSkillNodes(nodes: List<SkillNodeEntity>) { flow.value = nodes }
        override suspend fun insertSkillNode(node: SkillNodeEntity) {
            flow.update { list -> list.filter { it.id != node.id } + node }
        }
        override suspend fun getSkillNodeCount(): Int = flow.value.size
    }

    private class FakeSessionRepo(
        initial: ActiveSessionPreferences = ActiveSessionPreferences()
    ) : SessionRepository {
        private val flow = MutableStateFlow(initial)
        override val activeSessionFlow: StateFlow<ActiveSessionPreferences> = flow.asStateFlow()
        override fun getActiveSession(): ActiveSessionPreferences = flow.value
        override suspend fun saveActiveSession(session: ActiveSessionPreferences) { flow.value = session }
        override suspend fun clearSession() { flow.value = ActiveSessionPreferences() }
    }

    @Test
    @DisplayName("WP-77: Onboarding defines 3 interactive slides covering visual intuition, 3 modes, and Cluster 01")
    fun testThreeOnboardingSlidesPresent() {
        assertEquals(3, OnboardingSlides.ALL.size)
        assertTrue(OnboardingSlides.ALL[0].title.contains("Untangle", ignoreCase = true))
        assertTrue(OnboardingSlides.ALL[1].body.contains("LEARN") && OnboardingSlides.ALL[1].body.contains("BUILD") && OnboardingSlides.ALL[1].body.contains("PREDICT"))
        assertTrue(OnboardingSlides.ALL[2].title.contains("Two Pointers"))
    }

    @Test
    @DisplayName("WP-77: Onboarding auto-shows once on fresh state and persists completion via SessionRepository")
    fun testOnboardingAppearsOnceAndPersists() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = FakeSessionRepo(ActiveSessionPreferences(hasCompletedOnboarding = false))
        val vm = SkillMapViewModel(FakeDao(), repo, dispatcher)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showOnboarding, "Fresh launch must display onboarding")
        assertFalse(vm.uiState.value.hasCompletedOnboarding)

        vm.processIntent(SkillMapIntent.CompleteOnboarding(unlockAllNodes = false))
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showOnboarding)
        assertTrue(vm.uiState.value.hasCompletedOnboarding)
        assertTrue(repo.getActiveSession().hasCompletedOnboarding)
        assertFalse(repo.getActiveSession().freeExplorationUnlocked)

        // Second launch with persisted preference does NOT auto-show onboarding
        val vm2 = SkillMapViewModel(FakeDao(), repo, dispatcher)
        advanceUntilIdle()
        assertFalse(vm2.uiState.value.showOnboarding)

        // Manual [?] button can still reopen onboarding
        vm2.processIntent(SkillMapIntent.ShowOnboarding(true))
        assertTrue(vm2.uiState.value.showOnboarding)
    }

    @Test
    @DisplayName("WP-77: Choosing Unlock All Nodes on Slide 3 persists freeExplorationUnlocked and unlocks all 14 nodes")
    fun testUnlockAllNodesFromOnboarding() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = FakeSessionRepo(ActiveSessionPreferences(hasCompletedOnboarding = false))
        val vm = SkillMapViewModel(FakeDao(), repo, dispatcher)
        advanceUntilIdle()

        vm.processIntent(SkillMapIntent.CompleteOnboarding(unlockAllNodes = true))
        advanceUntilIdle()

        assertTrue(repo.getActiveSession().hasCompletedOnboarding)
        assertTrue(repo.getActiveSession().freeExplorationUnlocked)
        assertTrue(vm.uiState.value.freeExplorationUnlocked)
        assertEquals(14, vm.uiState.value.unlockedCount)
    }
}
