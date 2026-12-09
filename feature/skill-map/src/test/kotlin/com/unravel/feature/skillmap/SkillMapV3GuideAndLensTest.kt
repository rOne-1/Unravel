package com.unravel.feature.skillmap

import com.unravel.core.database.dao.SkillNodeDao
import com.unravel.core.database.entity.SkillNodeEntity
import com.unravel.core.database.model.ActiveSessionPreferences
import com.unravel.core.database.repository.SessionRepository
import com.unravel.core.database.seed.CurriculumSeed
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.feature.skillmap.model.SkillMapIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class SkillMapV3GuideAndLensTest {

    private class FakeDao : SkillNodeDao {
        private val flow = MutableStateFlow(CurriculumSeed.INITIAL_SKILL_NODES)
        override fun getAllSkillNodes(): Flow<List<SkillNodeEntity>> = flow
        override suspend fun getSkillNodeById(id: String): SkillNodeEntity? = flow.value.find { it.id == id }
        override suspend fun insertSkillNodes(nodes: List<SkillNodeEntity>) { flow.value = nodes }
        override suspend fun insertSkillNode(node: SkillNodeEntity) { flow.value = flow.value + node }
        override suspend fun getSkillNodeCount(): Int = flow.value.size
        override suspend fun updateMasteryState(id: String, masteryState: String) = Unit
        override suspend fun updateUnlockedState(id: String, isUnlocked: Boolean) = Unit
        override suspend fun markConceptBlueprintSeen(algorithmId: String) = Unit
        override suspend fun markGuidedLearnCompleted(algorithmId: String) = Unit
    }

    private class FakeRepo : SessionRepository {
        private val flow = MutableStateFlow(ActiveSessionPreferences(hasCompletedOnboarding = true))
        override val activeSessionFlow: StateFlow<ActiveSessionPreferences> = flow.asStateFlow()
        override fun getActiveSession(): ActiveSessionPreferences = flow.value
        override suspend fun saveActiveSession(session: ActiveSessionPreferences) { flow.value = session }
        override suspend fun clearSession() { flow.value = ActiveSessionPreferences() }
    }

    @Test
    @DisplayName("WP-98: SkillMap uses Everyday cluster titles & human badges by default and switches cleanly to Technical")
    fun testEverydayClusterTitlesAndHumanBadges() {
        val repo = FakeRepo()
        val vm = SkillMapViewModel(FakeDao(), repo, Dispatchers.Unconfined)

        // Default EVERYDAY lens
        val everydayState = vm.uiState.value
        assertEquals(ExperienceLens.EVERYDAY, everydayState.experienceLens)
        assertEquals("Finding Things in a Line", everydayState.clusterBounds.first().title)
        assertFalse(
            everydayState.nodes.any { it.humanBadge.contains("O(") },
            "EVERYDAY Skill Map badges must not expose raw Big-O notation"
        )

        // Toggle [Aa] sheet & switch to TECHNICAL_CODE
        vm.onIntent(SkillMapIntent.ToggleAccessibilitySheet(true))
        assertTrue(vm.uiState.value.isAccessibilitySheetVisible)
        vm.onIntent(SkillMapIntent.SetExperienceLens(ExperienceLens.TECHNICAL_CODE))
        vm.onIntent(SkillMapIntent.SetCalmMotionEnabled(true))
        vm.onIntent(SkillMapIntent.SetColorBlindSymbolsEnabled(false))
        vm.onIntent(SkillMapIntent.SetHapticsEnabled(false))

        val techState = vm.uiState.value
        assertEquals(ExperienceLens.TECHNICAL_CODE, techState.experienceLens)
        assertTrue(techState.calmMotionEnabled)
        assertFalse(techState.colorBlindSymbolsEnabled)
        assertFalse(techState.hapticsEnabled)
        assertTrue(
            SkillMapViewModel.formatHumanBadge("ARRAY", AlgorithmId.BINARY_SEARCH, ExperienceLens.TECHNICAL_CODE)
                .contains("O(log n)")
        )

        // Re-open Welcome Tour via [? Guide] anytime even after onboarding is completed
        vm.onIntent(SkillMapIntent.ShowOnboarding(true))
        assertTrue(vm.uiState.value.showOnboarding)
    }

    @Test
    @DisplayName("WP-104: OnboardingSlides.forLens(true) uses Watch/Try/Decide and Learning Path without LEARN/BUILD/PREDICT/DAG")
    fun testOnboardingSlidesEverydayParity() {
        val everydaySlides = com.unravel.feature.skillmap.ui.OnboardingSlides.forLens(isEverydayLens = true)
        val combinedEveryday = everydaySlides.joinToString(" ") { "${it.eyebrow} ${it.title} ${it.body}" }
        assertTrue(combinedEveryday.contains("Watch"))
        assertTrue(combinedEveryday.contains("Try"))
        assertTrue(combinedEveryday.contains("Decide"))
        assertTrue(combinedEveryday.contains("Learning Path"))
        assertFalse(combinedEveryday.contains("LEARN"))
        assertFalse(combinedEveryday.contains("BUILD"))
        assertFalse(combinedEveryday.contains("PREDICT"))
        assertFalse(combinedEveryday.contains("DAG"))

        val techSlides = com.unravel.feature.skillmap.ui.OnboardingSlides.forLens(isEverydayLens = false)
        val combinedTech = techSlides.joinToString(" ") { "${it.eyebrow} ${it.title} ${it.body}" }
        assertTrue(combinedTech.contains("LEARN"))
        assertTrue(combinedTech.contains("PREDICT"))
    }
}
