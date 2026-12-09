package com.unravel.feature.racemode

import com.unravel.core.database.model.ActiveSessionPreferences
import com.unravel.core.database.repository.SessionRepository
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.feature.racemode.model.RaceModeIntent
import com.unravel.feature.racemode.ui.CuratedRaceGuideMatchups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class RaceGuideAndLensTest {

    private class InMemorySessionRepo : SessionRepository {
        private val flow = MutableStateFlow(ActiveSessionPreferences())
        override val activeSessionFlow: StateFlow<ActiveSessionPreferences> = flow.asStateFlow()
        override fun getActiveSession(): ActiveSessionPreferences = flow.value
        override suspend fun saveActiveSession(session: ActiveSessionPreferences) { flow.value = session }
        override suspend fun clearSession() { flow.value = ActiveSessionPreferences() }
    }

    @Test
    @DisplayName("WP-98: RaceGuideSheet curated matchups launch deterministically and [Aa] sheet updates persist")
    fun testRaceGuideMatchupsAndAccessibilitySheet() {
        val repo = InMemorySessionRepo()
        val vm = RaceModeViewModel(dispatcher = Dispatchers.Unconfined, sessionRepository = repo)

        // Open and close [? Guide]
        vm.onIntent(RaceModeIntent.ToggleGuideSheet(true))
        assertTrue(vm.uiState.value.isGuideSheetVisible)
        assertEquals(3, CuratedRaceGuideMatchups.ALL.size)

        // Launch curated matchup from RaceGuideSheet (All-Roads Dijkstra vs Guided Compass A*)
        val aStarTip = CuratedRaceGuideMatchups.ALL.first { it.matchupId == "dijkstra_vs_astar" }
        vm.onIntent(RaceModeIntent.SelectMatchup(aStarTip.matchupId))
        vm.onIntent(RaceModeIntent.ToggleGuideSheet(false))
        assertEquals("dijkstra_vs_astar", vm.uiState.value.selectedMatchupId)
        assertFalse(vm.uiState.value.isGuideSheetVisible)
        assertTrue(vm.uiState.value.framesA.isNotEmpty() && vm.uiState.value.framesB.isNotEmpty())

        // Open [Aa] Accessibility sheet & persist preferences
        vm.onIntent(RaceModeIntent.ToggleAccessibilitySheet(true))
        assertTrue(vm.uiState.value.isAccessibilitySheetVisible)
        vm.onIntent(RaceModeIntent.SetExperienceLens(ExperienceLens.TECHNICAL_CODE))
        vm.onIntent(RaceModeIntent.SetCalmMotionEnabled(true))
        vm.onIntent(RaceModeIntent.SetColorBlindSymbolsEnabled(false))
        vm.onIntent(RaceModeIntent.SetHapticsEnabled(false))

        assertEquals(ExperienceLens.TECHNICAL_CODE, vm.uiState.value.experienceLens)
        assertEquals("TECHNICAL_CODE", repo.getActiveSession().experienceLens)
        assertTrue(repo.getActiveSession().calmMotionEnabled)
        assertFalse(repo.getActiveSession().colorBlindSymbolsEnabled)
        assertFalse(repo.getActiveSession().hapticsEnabled)
    }

    @Test
    @DisplayName("WP-104: formatRacePaneSubheader emits plain-English speed intuition in EVERYDAY and Big-O in TECHNICAL_CODE")
    fun testRacePaneSubheaderLensParity() {
        for (algorithmId in com.unravel.core.engine.model.AlgorithmId.entries) {
            val everyday = com.unravel.feature.racemode.ui.formatRacePaneSubheader(algorithmId, ExperienceLens.EVERYDAY)
            val technical = com.unravel.feature.racemode.ui.formatRacePaneSubheader(algorithmId, ExperienceLens.TECHNICAL_CODE)
            assertTrue(everyday.isNotBlank(), "Everyday subheader blank for $algorithmId")
            assertFalse(everyday.contains("O("), "Everyday subheader leaked Big-O for $algorithmId: $everyday")
            assertTrue(technical.contains("O("), "Technical subheader missing Big-O for $algorithmId: $technical")
        }
    }
}
