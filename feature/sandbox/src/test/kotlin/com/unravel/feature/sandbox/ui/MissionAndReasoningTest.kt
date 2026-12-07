package com.unravel.feature.sandbox.ui

import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.StepActionCategory
import com.unravel.feature.sandbox.model.SandboxMode
import com.unravel.feature.sandbox.model.SandboxUiState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class MissionAndReasoningTest {

    @Test
    @DisplayName("WP-73: MissionBannerFormatter displays clean PREDICT sync telemetry without gamification emoji")
    fun testPredictTelemetryFormatting() {
        val state = SandboxUiState(
            algorithmId = AlgorithmId.BUBBLE_SORT,
            sandboxMode = SandboxMode.CHALLENGE_BE_THE_ALGO,
            challengeAttemptsTotal = 5,
            challengeAttemptsCorrect = 4
        )
        val readout = MissionBannerFormatter.formatGoalReadout(state)
        assertEquals("DECISIONS: 4/5 (80% SYNC)", readout)
        assertFalse(readout.contains("🔥"), "Anti-gamification rule forbids fire streak emoji")
    }

    @Test
    @DisplayName("WP-73: StepCategoryBadgeFormatter maps every StepActionCategory to non-blank concise tag")
    fun testAllStepActionCategoriesMapped() {
        for (category in StepActionCategory.entries) {
            val label = StepCategoryBadgeFormatter.labelFor(category)
            assertTrue(label.isNotBlank(), "Category $category must map to non-blank label")
        }
        assertEquals("RELAX EDGE", StepCategoryBadgeFormatter.labelFor(StepActionCategory.RELAX_EDGE))
        assertEquals("LOCKED", StepCategoryBadgeFormatter.labelFor(StepActionCategory.INVARIANT_LOCKED))
    }
}
