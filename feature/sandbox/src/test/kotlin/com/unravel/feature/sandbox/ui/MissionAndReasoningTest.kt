package com.unravel.feature.sandbox.ui

import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExperienceLens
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
    @DisplayName("WP-73 / WP-104: MissionBannerFormatter displays clean PREDICT telemetry in both TECHNICAL_CODE and EVERYDAY lenses")
    fun testPredictTelemetryFormatting() {
        val techState = SandboxUiState(
            algorithmId = AlgorithmId.BUBBLE_SORT,
            sandboxMode = SandboxMode.CHALLENGE_BE_THE_ALGO,
            experienceLens = ExperienceLens.TECHNICAL_CODE,
            challengeAttemptsTotal = 5,
            challengeAttemptsCorrect = 4
        )
        val techReadout = MissionBannerFormatter.formatGoalReadout(techState)
        assertEquals("DECISIONS: 4/5 (80% SYNC)", techReadout)
        assertFalse(techReadout.contains("🔥"), "Anti-gamification rule forbids fire streak emoji")

        val everydayState = techState.copy(experienceLens = ExperienceLens.EVERYDAY)
        val everydayReadout = MissionBannerFormatter.formatGoalReadout(everydayState)
        assertEquals("Correct: 4 of 5 (80%)", everydayReadout)
        assertFalse(everydayReadout.contains("SYNC"))
        assertFalse(everydayReadout.contains("🔥"))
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
