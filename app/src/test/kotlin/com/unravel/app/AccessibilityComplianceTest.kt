package com.unravel.app

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.canvasrenderer.accessibility.buildCanvasAccessibilitySummary
import com.unravel.core.designsystem.accessibility.UnravelAccessibilityTokens
import com.unravel.core.designsystem.theme.UnravelTypography
import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.generator.InputPresetGenerator
import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VisualStructureState
import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * WP-99 / A11Y-02 / A11Y-04 Automated Accessibility Compliance Gate.
 * Permanently enforces across SkillMapScreen, SandboxScreen, RaceModeScreen, and shared sheets:
 * 1. Zero raw `.clickable` modifiers (100% of interactive controls use `unravelAccessibleClick`
 *    which enforces >= 48.dp x 48.dp touch bounds via `minimumInteractiveComponentSize()`,
 *    explicit `Role`, and non-blank `contentDescription`).
 * 2. Persistent `[? Guide]` and `[Aa]` controls present across all 3 top-level screens.
 * 3. Typography & touch floor compliance (>= 48.dp, >= 12.sp interactive labels).
 * 4. Plain-English TalkBack summaries across all 4 canvas structure types.
 */
@OptIn(ExperimentalUuidApi::class)
class AccessibilityComplianceTest {

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        return dir
    }

    @Test
    @DisplayName("WP-99 / WP-106: 0 raw .clickable modifiers across app, core/*, and feature/* src/main")
    fun testZeroRawClickableModifiersAcrossAllFeatureModules() {
        val root = resolveRepoRoot()
        val uiDirs = listOf(
            File(root, "app/src/main/kotlin"),
            File(root, "core/design-system/src/main/kotlin"),
            File(root, "core/canvas-renderer/src/main/kotlin"),
            File(root, "core/database/src/main/kotlin"),
            File(root, "core/dsa-engine/src/main/kotlin"),
            File(root, "feature/sandbox/src/main/kotlin"),
            File(root, "feature/skill-map/src/main/kotlin"),
            File(root, "feature/race-mode/src/main/kotlin")
        )

        val violations = mutableListOf<String>()
        val rawClickableRegex = Regex("""\.clickable\s*[({]""")

        for (dir in uiDirs) {
            assertTrue(dir.exists(), "Expected source directory to exist: ${dir.absolutePath}")
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    if (file.name == "UnravelAccessibility.kt") return@forEach // defines unravelAccessibleClick
                    file.readLines().forEachIndexed { idx, line ->
                        if (rawClickableRegex.containsMatchIn(line)) {
                            violations += "${file.name}:${idx + 1}: ${line.trim()}"
                        }
                    }
                }
        }

        assertEquals(
            emptyList<String>(),
            violations,
            "All interactive controls must use Modifier.unravelAccessibleClick (>= 48.dp + Role + contentDescription)"
        )
    }

    @Test
    @DisplayName("WP-99: All 3 top-level screens expose persistent [? Guide] and [Aa] Accessibility Quick-Settings")
    fun testAllThreeScreensExposeAlwaysOnGuideAndAccessibilityControls() {
        val root = resolveRepoRoot()
        val screens = listOf(
            File(root, "feature/skill-map/src/main/kotlin/com/unravel/feature/skillmap/SkillMapScreen.kt"),
            File(root, "feature/sandbox/src/main/kotlin/com/unravel/feature/sandbox/SandboxScreen.kt"),
            File(root, "feature/race-mode/src/main/kotlin/com/unravel/feature/racemode/RaceModeScreen.kt")
        )

        for (screen in screens) {
            val text = screen.readText()
            assertTrue(text.contains("\"? Guide\""), "${screen.name} must expose persistent labeled [? Guide] pill")
            assertTrue(text.contains("\"Aa\""), "${screen.name} must expose persistent [Aa] Quick-Settings pill")
            assertTrue(
                text.contains("AccessibilityQuickSettingsSheet("),
                "${screen.name} must wire shared AccessibilityQuickSettingsSheet"
            )
            assertTrue(
                text.contains("unravelAccessibleClick("),
                "${screen.name} must use unravelAccessibleClick for >= 48.dp hit bounds"
            )
        }
    }

    @Test
    @DisplayName("WP-99: Touch floor >= 48.dp, interactive typography >= 12.sp, and all 4 canvases provide TalkBack summaries")
    fun testTouchFloorsTypographyFloorsAndFourCanvasTalkBackSummaries() {
        assertTrue(UnravelAccessibilityTokens.MinTouchTargetDp >= 48.dp)
        val typo = UnravelTypography()
        assertTrue(typo.pillLabelAccessible.fontSize >= 12.sp)
        assertTrue(typo.captionAccessible.fontSize >= 12.sp)
        assertTrue(typo.storyCardBody.fontSize >= 13.5.sp)

        val states = listOf(
            InputPresetGenerator.generateInitialState(preset = InputPreset.RANDOM, size = 5, seed = 42L),
            InputPresetGenerator.generateLinkedListState(listOf(10, 20, 30)),
            VisualStructureState.HierarchyTreeState(
                nodes = persistentListOf(TreeNode(id = Uuid.random(), value = 50))
            ),
            GraphLayoutEngine.layoutGrid(rows = 3, cols = 3)
        )
        for (st in states) {
            val summary = buildCanvasAccessibilitySummary(st, ExperienceLens.EVERYDAY)
            assertTrue(summary.isNotBlank(), "Canvas TalkBack summary must be non-blank for $st")
        }
    }
}
