package com.unravel.feature.sandbox.ui

import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.model.SandboxCategory
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class BuildModeWorkbenchTest {

    @Test
    @DisplayName("WP-75: BuildPresetLabeler provides non-blank pedagogical tags for all 4 categories x all presets")
    fun testPedagogicalPresetTags() {
        for (category in SandboxCategory.entries) {
            for (preset in InputPreset.entries) {
                val label = BuildPresetLabeler.labelFor(category, preset)
                assertTrue(label.isNotBlank(), "$category/$preset must have a non-blank pedagogical tag")
            }
        }
    }
}
