package com.unravel.feature.sandbox.ui

import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.SandboxCategory
import com.unravel.feature.sandbox.SandboxViewModel
import com.unravel.feature.sandbox.model.SandboxIntent
import com.unravel.feature.sandbox.model.SandboxMode
import com.unravel.feature.sandbox.model.TopicGuideTab
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class TopicGuideHubTest {

    @Test
    @DisplayName("WP-95: TopicHowToUseCatalog covers all 4 SandboxCategory types with Watch, Try touch/dock, and Decide tips")
    fun testAllFourStructureCategoriesHaveCompleteTutorials() {
        for (category in SandboxCategory.entries) {
            val tut = TopicHowToUseCatalog.tutorialFor(category)
            assertTrue(tut.watchTip.isNotBlank(), "$category missing watchTip")
            assertTrue(tut.tryTouchTip.isNotBlank(), "$category missing tryTouchTip")
            assertTrue(tut.tryDockTip.isNotBlank(), "$category missing tryDockTip")
            assertTrue(tut.decideTip.isNotBlank(), "$category missing decideTip")
        }
    }

    @Test
    @DisplayName("WP-95: Always-on 3-Tab Guide Hub supports tab switching, contextual Tab 2 launch, tip restoration, and Code Drawer launch")
    fun testGuideHubTabSwitchingRestoreTipsAndCodeBridgeLaunch() {
        val vm = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.QUICK_SORT,
            dispatcher = Dispatchers.Unconfined,
            resumeSession = false
        )

        // Contextual dock [?] launches straight into Tab 2 (How to Use)
        vm.processIntent(SandboxIntent.OpenTopicGuide(TopicGuideTab.HOW_TO_USE))
        assertTrue(vm.uiState.value.isConceptSheetVisible)
        assertEquals(TopicGuideTab.HOW_TO_USE, vm.uiState.value.activeGuideTab)

        // Switch across all 3 tabs
        vm.processIntent(SandboxIntent.SelectTopicGuideTab(TopicGuideTab.THE_IDEA))
        assertEquals(TopicGuideTab.THE_IDEA, vm.uiState.value.activeGuideTab)

        vm.processIntent(SandboxIntent.SelectTopicGuideTab(TopicGuideTab.CS_BRIDGE))
        assertEquals(TopicGuideTab.CS_BRIDGE, vm.uiState.value.activeGuideTab)

        // Dismiss inline mode banner then restore it from Tab 2 (0 permanently lost tutorials)
        vm.processIntent(SandboxIntent.DismissModeBanner(SandboxMode.DIRECT_EDIT))
        assertTrue(SandboxMode.DIRECT_EDIT in vm.uiState.value.dismissedModeBanners)

        vm.processIntent(SandboxIntent.RestoreInlineModeTips)
        assertTrue(vm.uiState.value.dismissedModeBanners.isEmpty())

        // Launch Code Drawer from Tab 3
        vm.processIntent(SandboxIntent.OpenCodeBridgeFromGuide)
        assertFalse(vm.uiState.value.isConceptSheetVisible)
        assertTrue(vm.uiState.value.isCodeBridgeRevealed)
    }
}
