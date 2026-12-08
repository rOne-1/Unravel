package com.unravel.feature.sandbox

import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.EverydayHumanLensMapper
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.VisualStructureState
import com.unravel.feature.sandbox.model.SandboxIntent
import com.unravel.feature.sandbox.model.SandboxMode
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class TheoryFirstSandboxTest {

    @Test
    @DisplayName("WP-96: Default EVERYDAY lens hides LiveCodeTraceSheet behind progressive disclosure bar and emits zero jargon")
    fun testDefaultEverydayLensHidesCodeAndUsesHumanModeLabels() {
        val vm = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.BINARY_SEARCH,
            dispatcher = Dispatchers.Unconfined,
            resumeSession = false
        )
        val state = vm.uiState.value

        assertEquals(ExperienceLens.EVERYDAY, state.experienceLens)
        assertFalse(state.isCodeBridgeRevealed)
        assertFalse(shouldShowCodeTraceSheet(state), "LiveCodeTraceSheet must be hidden by default in EVERYDAY lens")

        // Human mode labels in EVERYDAY lens
        assertEquals("Watch", SandboxMode.PLAYBACK.labelForLens(ExperienceLens.EVERYDAY))
        assertEquals("Try", SandboxMode.DIRECT_EDIT.labelForLens(ExperienceLens.EVERYDAY))
        assertEquals("Decide", SandboxMode.CHALLENGE_BE_THE_ALGO.labelForLens(ExperienceLens.EVERYDAY))

        // Zero banned jargon tokens on initial frame narrative & pointers
        val frame = requireNotNull(state.currentFrame)
        for (banned in EverydayHumanLensMapper.BANNED_EVERYDAY_TOKENS) {
            assertFalse(frame.narrative.headline.contains(banned, ignoreCase = true))
            assertFalse(frame.narrative.causalReason.contains(banned, ignoreCase = true))
        }
        val ptrs = (frame.structureState as VisualStructureState.ArrayState).pointers.keys
        assertTrue("Start" in ptrs || "End" in ptrs, "Binary Search EVERYDAY must use human pointer roles (found $ptrs)")
    }

    @Test
    @DisplayName("WP-96: Progressive Next Step bar reveals/hides Code Drawer and lens switch preserves step index")
    fun testProgressiveCodeRevealAndInstantLensSwitch() {
        val vm = SandboxViewModel(
            initialAlgorithmId = AlgorithmId.QUICK_SORT,
            dispatcher = Dispatchers.Unconfined,
            resumeSession = false
        )

        // Advance to step 3
        repeat(3) { vm.processIntent(SandboxIntent.StepForward) }
        assertEquals(3, vm.uiState.value.currentFrameIndex)

        // Reveal & hide code bridge in EVERYDAY lens
        vm.processIntent(SandboxIntent.SetCodeBridgeRevealed(true))
        assertTrue(shouldShowCodeTraceSheet(vm.uiState.value))
        vm.processIntent(SandboxIntent.SetCodeBridgeRevealed(false))
        assertFalse(shouldShowCodeTraceSheet(vm.uiState.value))

        // Switch to TECHNICAL_CODE: preserves step index and docks LiveCodeTraceSheet by default
        vm.processIntent(SandboxIntent.SetExperienceLens(ExperienceLens.TECHNICAL_CODE))
        assertEquals(ExperienceLens.TECHNICAL_CODE, vm.uiState.value.experienceLens)
        assertEquals(3, vm.uiState.value.currentFrameIndex)
        assertTrue(shouldShowCodeTraceSheet(vm.uiState.value))

        // Switch back to EVERYDAY: preserves step index and collapses code sheet back to Next Step bar
        vm.processIntent(SandboxIntent.SetExperienceLens(ExperienceLens.EVERYDAY))
        assertEquals(ExperienceLens.EVERYDAY, vm.uiState.value.experienceLens)
        assertEquals(3, vm.uiState.value.currentFrameIndex)
        assertFalse(shouldShowCodeTraceSheet(vm.uiState.value))
    }
}
