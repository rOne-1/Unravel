package com.unravel.feature.sandbox.ui

import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.feature.sandbox.model.SandboxMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class ConceptBlueprintTest {

    @Test
    @DisplayName("WP-74: Every algorithm blueprint provides complete scannable ConceptBlueprintSheet copy")
    fun testAll14BlueprintsComplete() {
        for (id in AlgorithmId.entries) {
            val bp = AlgorithmBlueprintRegistry.getBlueprint(id)
            assertTrue(bp.tagline.isNotBlank(), "$id blank tagline")
            assertTrue(bp.mentalModelAnalogy.isNotBlank(), "$id blank mentalModelAnalogy")
            assertTrue(bp.coreInvariantRule.isNotBlank(), "$id blank coreInvariantRule")
            assertTrue(bp.tieBreakerSummary.isNotBlank(), "$id blank tieBreakerSummary")
            assertTrue(bp.worstCaseTrigger.isNotBlank(), "$id blank worstCaseTrigger")
        }
    }

    @Test
    @DisplayName("WP-74: SandboxMode exposes beginner-clear LEARN | BUILD | PREDICT labels and descriptions")
    fun testSandboxModeDisplayLabelsAndDescriptions() {
        assertEquals("LEARN", SandboxMode.PLAYBACK.displayLabel)
        assertEquals("BUILD", SandboxMode.DIRECT_EDIT.displayLabel)
        assertEquals("PREDICT", SandboxMode.CHALLENGE_BE_THE_ALGO.displayLabel)
        for (mode in SandboxMode.entries) {
            assertTrue(mode.modeDescription.isNotBlank(), "$mode must have a 1-line orientation description")
        }
    }
}
