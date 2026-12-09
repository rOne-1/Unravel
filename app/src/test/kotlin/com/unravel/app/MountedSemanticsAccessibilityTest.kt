package com.unravel.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.generator.InputPresetGenerator
import com.unravel.core.engine.generator.QuickSortGenerator
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.feature.racemode.RaceModeScreen
import com.unravel.feature.racemode.model.RaceModeUiState
import com.unravel.feature.sandbox.SandboxContent
import com.unravel.feature.sandbox.model.SandboxMode
import com.unravel.feature.sandbox.model.SandboxUiState
import com.unravel.feature.skillmap.SkillMapScreen
import com.unravel.feature.skillmap.layout.SkillMapLayoutCoordinates
import com.unravel.feature.skillmap.model.MasteryState
import com.unravel.feature.skillmap.model.SkillMapUiState
import com.unravel.feature.skillmap.model.SkillNodeUiModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * WP-106 / JC-69: Mounted Robolectric Compose `SemanticsNode` Accessibility Bounds Audit.
 * Mounts every top-level screen and key sheet in Compose, walks every interactive node
 * defining [SemanticsActions.OnClick], and asserts:
 * 1. Non-blank accessible `ContentDescription` or `Text`.
 * 2. Rendered `touchBoundsInRoot` / `boundsInRoot` width >= 47.5.dp and height >= 47.5.dp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MountedSemanticsAccessibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun assertAllClickablesAccessibleAnd48dp(screenLabel: String) {
        composeRule.waitForIdle()
        val clickableNodes = composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick), useUnmergedTree = false)
            .fetchSemanticsNodes()

        assertTrue("$screenLabel must render at least 1 clickable control", clickableNodes.isNotEmpty())

        val violations = mutableListOf<String>()
        val minBoundPx = with(composeRule.density) { 47.5.dp.toPx() }

        for (node in clickableNodes) {
            val label = extractAccessibleLabel(node)
            val touchBounds = node.touchBoundsInRoot
            val layoutBounds = node.boundsInRoot
            val effectiveWidth = maxOf(touchBounds.width, layoutBounds.width)
            val effectiveHeight = maxOf(touchBounds.height, layoutBounds.height)

            // Skip completely off-screen / zero-size hidden nodes (e.g., collapsed AnimatedVisibility)
            if (effectiveWidth <= 0f || effectiveHeight <= 0f) continue

            if (label.isBlank()) {
                violations += "[$screenLabel] Unlabeled clickable node id=${node.id} bounds=$layoutBounds"
            }
            if (effectiveWidth < minBoundPx || effectiveHeight < minBoundPx) {
                val wDp = with(composeRule.density) { effectiveWidth.toDp().value }
                val hDp = with(composeRule.density) { effectiveHeight.toDp().value }
                violations += "[$screenLabel] Sub-48dp clickable '$label': ${"%.1f".format(wDp)}dp x ${"%.1f".format(hDp)}dp"
            }
        }

        assertEquals(
            "Accessibility violations found on $screenLabel:\n${violations.joinToString("\n")}",
            emptyList<String>(),
            violations
        )
    }

    private fun extractAccessibleLabel(node: SemanticsNode): String {
        val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString(" ")
            ?.trim()
            .orEmpty()
        if (desc.isNotBlank()) return desc
        val text = node.config.getOrNull(SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }
            ?.trim()
            .orEmpty()
        return text
    }

    private fun sampleSandboxState(
        mode: SandboxMode,
        showGuideSheet: Boolean = false,
        revealCode: Boolean = false
    ): SandboxUiState {
        val initial = InputPresetGenerator.generateInitialState(InputPreset.RANDOM, size = 8, seed = 42L)
        val frames = QuickSortGenerator().generateFrames(initial, "", ExperienceLens.EVERYDAY)
        val blueprint = AlgorithmBlueprintRegistry.getBlueprint(AlgorithmId.QUICK_SORT)
        val codeSpec = AlgorithmBlueprintRegistry.getCodeSpec(AlgorithmId.QUICK_SORT)
        return SandboxUiState(
            algorithmId = AlgorithmId.QUICK_SORT,
            sandboxMode = mode,
            frames = frames,
            currentFrameIndex = 0,
            conceptBlueprint = blueprint,
            codeSpec = codeSpec,
            experienceLens = ExperienceLens.EVERYDAY,
            isConceptSheetVisible = showGuideSheet,
            isCodeBridgeRevealed = revealCode
        )
    }

    @Test
    fun skillMapScreen_allClickablesLabeledAnd48dp() {
        val sampleNodes = SkillMapLayoutCoordinates.NODE_COORDINATES.entries.mapIndexed { idx, (id, coords) ->
            SkillNodeUiModel(
                id = id,
                title = id.replace('_', ' '),
                category = "ARRAY",
                clusterIndex = (idx / 4) + 1,
                x = coords.first,
                y = coords.second,
                prerequisiteIds = persistentListOf(),
                isUnlocked = true,
                masteryState = MasteryState.UNEXPLORED
            )
        }.toImmutableList()

        composeRule.setContent {
            UnravelTheme {
                SkillMapScreen(
                    uiState = SkillMapUiState(
                        nodes = sampleNodes,
                        clusterBounds = SkillMapLayoutCoordinates.CLUSTER_BOUNDS,
                        experienceLens = ExperienceLens.EVERYDAY,
                        showOnboarding = false
                    ),
                    onIntent = {},
                    onNavigateToSandbox = { _, _ -> },
                    onNavigateToRaceMode = {}
                )
            }
        }
        assertAllClickablesAccessibleAnd48dp("SkillMapScreen")
    }

    @Test
    fun sandboxScreen_watchModeAndCodeDrawer_allClickablesLabeledAnd48dp() {
        composeRule.setContent {
            UnravelTheme {
                SandboxContent(
                    state = sampleSandboxState(mode = SandboxMode.PLAYBACK, revealCode = true),
                    onIntent = {},
                    onNavigateBack = {}
                )
            }
        }
        assertAllClickablesAccessibleAnd48dp("SandboxContent[Watch+Code]")
    }

    @Test
    fun sandboxScreen_tryAndDecideModes_allClickablesLabeledAnd48dp() {
        composeRule.setContent {
            UnravelTheme {
                SandboxContent(
                    state = sampleSandboxState(mode = SandboxMode.DIRECT_EDIT),
                    onIntent = {},
                    onNavigateBack = {}
                )
            }
        }
        assertAllClickablesAccessibleAnd48dp("SandboxContent[Try]")
    }

    @Test
    fun sandboxScreen_decideMode_allClickablesLabeledAnd48dp() {
        composeRule.setContent {
            UnravelTheme {
                SandboxContent(
                    state = sampleSandboxState(mode = SandboxMode.CHALLENGE_BE_THE_ALGO),
                    onIntent = {},
                    onNavigateBack = {}
                )
            }
        }
        assertAllClickablesAccessibleAnd48dp("SandboxContent[Decide]")
    }

    @Test
    fun sandboxScreen_topicGuideSheet_allClickablesLabeledAnd48dp() {
        composeRule.setContent {
            UnravelTheme {
                SandboxContent(
                    state = sampleSandboxState(mode = SandboxMode.PLAYBACK, showGuideSheet = true),
                    onIntent = {},
                    onNavigateBack = {}
                )
            }
        }
        assertAllClickablesAccessibleAnd48dp("SandboxContent[TopicGuideSheet]")
    }

    @Test
    fun raceModeScreen_allClickablesLabeledAnd48dp() {
        val initial = InputPresetGenerator.generateInitialState(InputPreset.RANDOM, size = 8, seed = 42L)
        val frames = QuickSortGenerator().generateFrames(initial, "", ExperienceLens.EVERYDAY)
        composeRule.setContent {
            UnravelTheme {
                RaceModeScreen(
                    uiState = RaceModeUiState(
                        algorithmA = AlgorithmId.BUBBLE_SORT,
                        algorithmB = AlgorithmId.QUICK_SORT,
                        framesA = frames,
                        framesB = frames,
                        experienceLens = ExperienceLens.EVERYDAY
                    ),
                    onIntent = {},
                    onNavigateBack = {}
                )
            }
        }
        assertAllClickablesAccessibleAnd48dp("RaceModeScreen")
    }

    @Test
    fun raceModeScreen_raceGuideSheet_allClickablesLabeledAnd48dp() {
        val initial = InputPresetGenerator.generateInitialState(InputPreset.RANDOM, size = 8, seed = 42L)
        val frames = QuickSortGenerator().generateFrames(initial, "", ExperienceLens.EVERYDAY)
        composeRule.setContent {
            UnravelTheme {
                RaceModeScreen(
                    uiState = RaceModeUiState(
                        algorithmA = AlgorithmId.BUBBLE_SORT,
                        algorithmB = AlgorithmId.QUICK_SORT,
                        framesA = frames,
                        framesB = frames,
                        experienceLens = ExperienceLens.EVERYDAY,
                        isGuideSheetVisible = true
                    ),
                    onIntent = {},
                    onNavigateBack = {}
                )
            }
        }
        assertAllClickablesAccessibleAnd48dp("RaceModeScreen[RaceGuideSheet]")
    }
}
