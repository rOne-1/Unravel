package com.unravel.feature.racemode

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.unravel.core.designsystem.accessibility.AccessibilityQuickSettingsSheet
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.SandboxCategory
import com.unravel.feature.racemode.engine.RaceAlgorithmCatalog
import com.unravel.feature.racemode.engine.RaceMatchup
import com.unravel.feature.racemode.model.RaceModeIntent
import com.unravel.feature.racemode.model.RaceModeUiState
import com.unravel.feature.racemode.ui.AdaptiveRaceLayout
import com.unravel.feature.racemode.ui.RaceGuideSheet
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource

/**
 * Stateful entry point route for the Split-Screen Race Mode screen.
 */
@Composable
fun RaceModeRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RaceModeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    RaceModeScreen(
        uiState = uiState,
        onIntent = viewModel::onIntent,
        onNavigateBack = onNavigateBack,
        modifier = modifier
    )
}

/**
 * Complete Split-Screen Race Mode screen hosting adaptive dual canvases,
 * top benchmark header with category chips and matchup selector,
 * and bottom floating frosted glass playback controls dock.
 */
@Composable
fun RaceModeScreen(
    uiState: RaceModeUiState,
    onIntent: (RaceModeIntent) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val glass = UnravelTheme.glass
    val hazeState = remember { HazeState() }

    val statusBarPadding = WindowInsets.statusBars.asPaddingValues()
    val navBarPadding = WindowInsets.navigationBars.asPaddingValues()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvasVoid)
    ) {
        val isLandscape = maxWidth > maxHeight

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Top Benchmark Telemetry & Selector Bar
            RaceModeTopBar(
                category = uiState.category,
                selectedMatchupId = uiState.selectedMatchupId,
                inputPreset = uiState.inputPreset,
                isDiverged = uiState.isDiverged,
                isRaceFinished = uiState.isRaceFinished,
                experienceLens = uiState.experienceLens,
                onCategorySelected = { onIntent(RaceModeIntent.SelectCategory(it)) },
                onMatchupSelected = { onIntent(RaceModeIntent.SelectMatchup(it)) },
                onPresetSelected = { onIntent(RaceModeIntent.SelectInputPreset(it)) },
                onOpenGuide = { onIntent(RaceModeIntent.ToggleGuideSheet(true)) },
                onOpenAccessibility = { onIntent(RaceModeIntent.ToggleAccessibilitySheet(true)) },
                onNavigateBack = onNavigateBack,
                isLandscape = isLandscape,
                topPadding = statusBarPadding.calculateTopPadding(),
                modifier = Modifier.fillMaxWidth()
            )

            // 2. Central Split Canvases with Refraction Divider & Real-Time Delta HUD
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .hazeSource(state = hazeState)
            ) {
                AdaptiveRaceLayout(
                    uiState = uiState,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // 2b. Causal Divergence Summary Banner on Race Completion (WP-79)
            val summary = uiState.divergenceSummary
            if (uiState.isRaceFinished && !summary.isNullOrBlank()) {
                val summaryShape = RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(summaryShape)
                        .background(colors.surfaceGlass)
                        .border(1.dp, colors.neonMint, summaryShape)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (uiState.experienceLens == ExperienceLens.EVERYDAY) {
                            "WHY IT FINISHED FIRST"
                        } else {
                            "CAUSAL DIVERGENCE SUMMARY"
                        },
                        style = typography.captionAccessible.copy(
                            color = colors.neonMint,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = summary,
                        style = typography.storyCardBody.copy(color = colors.textPrimary)
                    )
                }
            }

            // 3. Floating Frosted Glass Playback Controls Dock
            RaceModeFloatingDock(
                isPlaying = uiState.isPlaying,
                playbackSpeed = uiState.playbackSpeed,
                isRaceFinished = uiState.isRaceFinished,
                onTogglePlayPause = { onIntent(RaceModeIntent.TogglePlayPause) },
                onStepForward = { onIntent(RaceModeIntent.StepForward) },
                onStepBackward = { onIntent(RaceModeIntent.StepBackward) },
                onResetRace = { onIntent(RaceModeIntent.ResetRace) },
                onCycleSpeed = {
                    val nextSpeed = when (uiState.playbackSpeed) {
                        0.5f -> 1.0f
                        1.0f -> 2.0f
                        2.0f -> 3.0f
                        else -> 0.5f
                    }
                    onIntent(RaceModeIntent.SetSpeed(nextSpeed))
                },
                hazeState = hazeState,
                bottomPadding = navBarPadding.calculateBottomPadding(),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // WP-98: Always-Available Side-by-Side Compare Guide Sheet ([? Guide])
        if (uiState.isGuideSheetVisible) {
            RaceGuideSheet(
                experienceLens = uiState.experienceLens,
                onLaunchMatchup = { matchupId -> onIntent(RaceModeIntent.SelectMatchup(matchupId)) },
                onDismiss = { onIntent(RaceModeIntent.ToggleGuideSheet(false)) }
            )
        }

        // WP-98: Shared [Aa] Display, Language & Accessibility Quick-Settings Sheet
        if (uiState.isAccessibilitySheetVisible) {
            AccessibilityQuickSettingsSheet(
                isEverydayLens = uiState.experienceLens == ExperienceLens.EVERYDAY,
                calmMotionEnabled = uiState.calmMotionEnabled,
                colorBlindSymbolsEnabled = uiState.colorBlindSymbolsEnabled,
                hapticsEnabled = uiState.hapticsEnabled,
                onSelectEverydayLens = { everyday ->
                    onIntent(
                        RaceModeIntent.SetExperienceLens(
                            if (everyday) ExperienceLens.EVERYDAY else ExperienceLens.TECHNICAL_CODE
                        )
                    )
                },
                onToggleCalmMotion = { enabled -> onIntent(RaceModeIntent.SetCalmMotionEnabled(enabled)) },
                onToggleColorBlindSymbols = { enabled -> onIntent(RaceModeIntent.SetColorBlindSymbolsEnabled(enabled)) },
                onToggleHaptics = { enabled -> onIntent(RaceModeIntent.SetHapticsEnabled(enabled)) },
                onDismiss = { onIntent(RaceModeIntent.ToggleAccessibilitySheet(false)) }
            )
        }
    }
}

/**
 * Top bar housing navigation, title telemetry, [? Guide], [Aa], category selector chips, and matchup options.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RaceModeTopBar(
    category: SandboxCategory,
    selectedMatchupId: String,
    inputPreset: InputPreset,
    isDiverged: Boolean,
    isRaceFinished: Boolean,
    experienceLens: ExperienceLens,
    onCategorySelected: (SandboxCategory) -> Unit,
    onMatchupSelected: (String) -> Unit,
    onPresetSelected: (InputPreset) -> Unit,
    onOpenGuide: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onNavigateBack: () -> Unit,
    isLandscape: Boolean,
    topPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val isEveryday = experienceLens == ExperienceLens.EVERYDAY

    val availableMatchups = remember(category) {
        RaceAlgorithmCatalog.getMatchupsByCategory(category)
    }

    Column(
        modifier = modifier
            .background(colors.canvasVoid)
            .padding(top = topPadding + 6.dp, start = 12.dp, end = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Row 1: Back Navigation, Brand Title, [? Guide], [Aa], Status Badge
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Back Button (>= 48.dp touch bounds)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.structuralSlateMuted)
                        .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(8.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Navigate back to Learning Path",
                            role = Role.Button,
                            onClick = onNavigateBack
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "◀ Back",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // Title Telemetry
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "UNRAVEL",
                            style = typography.telemetryHero.copy(
                                color = colors.neonMint,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = if (isEveryday) "· COMPARE" else "// RACE MODE",
                            style = typography.captionAccessible.copy(
                                color = colors.textTelemetry,
                                letterSpacing = 0.8.sp
                            )
                        )
                    }
                    Text(
                        text = if (isEveryday) "SIDE-BY-SIDE COMPARE" else "DUAL-ENGINE BENCHMARK",
                        style = typography.captionAccessible.copy(color = colors.textTelemetry)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // WP-98: Always-available [? Guide] pill (>= 48.dp)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.electricVioletDeep.copy(alpha = 0.35f))
                        .border(1.dp, colors.electricVioletBright, RoundedCornerShape(10.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Open Side-by-Side Compare Guide",
                            role = Role.Button,
                            onClick = onOpenGuide
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "? Guide",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // WP-98: Shared [Aa] Accessibility Quick-Settings button (>= 48.dp)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.structuralSlateMuted)
                        .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(10.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Display, language, and accessibility settings",
                            role = Role.Button,
                            onClick = onOpenAccessibility
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aa",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // Status Indicator Pill
                when {
                    isRaceFinished -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.neonMint)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "FINISHED 🏆",
                                style = typography.captionAccessible.copy(
                                    color = colors.canvasVoid,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    isDiverged -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.coralFlame)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isEveryday) "AHEAD ⚡" else "DIVERGED ⚠️",
                                style = typography.captionAccessible.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.structuralSlateMuted)
                                .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "SYNCED",
                                style = typography.captionAccessible.copy(
                                    color = colors.textTelemetry,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }
        }

        // Row 2: Category Selector Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val categories = listOf(
                Pair(SandboxCategory.ARRAY_POINTER, "Sorting & Arrays"),
                Pair(SandboxCategory.LINKED_STACK_QUEUE, "Pointers & Lists"),
                Pair(SandboxCategory.HIERARCHICAL_TREE, "Trees"),
                Pair(SandboxCategory.SPATIAL_GRID_GRAPH, "Graphs")
            )

            for ((cat, label) in categories) {
                val isSelected = cat == category
                val shape = RoundedCornerShape(8.dp)
                val bg = if (isSelected) colors.surfaceGlass else colors.surfaceGlass.copy(alpha = 0.45f)
                val border = if (isSelected) colors.neonMint else colors.surfaceGlassBorder
                val textColor = if (isSelected) colors.neonMint else colors.textTelemetry

                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(bg)
                        .border(1.dp, border, shape)
                        .unravelAccessibleClick(
                            contentDescription = "Category $label",
                            role = Role.Tab,
                            stateDescription = if (isSelected) "Selected" else "Not selected",
                            onClick = { onCategorySelected(cat) }
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = typography.pillLabelAccessible.copy(
                            color = textColor,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                }
            }
        }

        // Row 3: Matchup Options in Selected Category
        if (availableMatchups.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (matchup in availableMatchups) {
                    val isMatchupSelected = matchup.id == selectedMatchupId
                    val shape = RoundedCornerShape(6.dp)
                    val bg = if (isMatchupSelected) colors.structuralSlateMuted else colors.canvasVoid
                    val border = if (isMatchupSelected) colors.electricVioletBright else colors.surfaceGlassBorder
                    val textColor = if (isMatchupSelected) colors.electricVioletBright else colors.textTelemetry

                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(bg)
                            .border(1.dp, border, shape)
                            .unravelAccessibleClick(
                                contentDescription = "Matchup ${matchup.title}",
                                role = Role.Tab,
                                stateDescription = if (isMatchupSelected) "Selected" else "Not selected",
                                onClick = { onMatchupSelected(matchup.id) }
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = matchup.title,
                            style = typography.pillLabelAccessible.copy(
                                color = textColor,
                                fontWeight = if (isMatchupSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        )
                    }
                }
            }
        }

        // Row 4: Dataset Preset Pills for Sorting & Arrays (Random / Nearly Sorted / Reversed)
        if (category == SandboxCategory.ARRAY_POINTER) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val presets = listOf(
                    InputPreset.RANDOM to "Random",
                    InputPreset.NEARLY_SORTED to "Nearly Sorted",
                    InputPreset.REVERSED to "Reversed"
                )
                for ((preset, label) in presets) {
                    val selected = preset == inputPreset
                    val shape = RoundedCornerShape(6.dp)
                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(if (selected) colors.neonMint.copy(alpha = 0.2f) else colors.canvasVoid)
                            .border(
                                1.dp,
                                if (selected) colors.neonMint else colors.surfaceGlassBorder,
                                shape
                            )
                            .unravelAccessibleClick(
                                contentDescription = "Dataset preset $label",
                                role = Role.Tab,
                                stateDescription = if (selected) "Selected" else "Not selected",
                                onClick = { onPresetSelected(preset) }
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = typography.pillLabelAccessible.copy(
                                color = if (selected) colors.neonMint else colors.textTelemetry,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating frosted glass playback controls dock at screen bottom.
 */
@Composable
private fun RaceModeFloatingDock(
    isPlaying: Boolean,
    playbackSpeed: Float,
    isRaceFinished: Boolean,
    onTogglePlayPause: () -> Unit,
    onStepForward: () -> Unit,
    onStepBackward: () -> Unit,
    onResetRace: () -> Unit,
    onCycleSpeed: () -> Unit,
    hazeState: HazeState,
    bottomPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val glass = UnravelTheme.glass

    val dockShape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(bottom = bottomPadding)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .hazeBlur(
                    input = HazeInput.Sources(hazeState),
                    style = glass.toHazeBlurStyle()
                )
                .clip(dockShape)
                .background(colors.surfaceGlass)
                .border(1.dp, colors.surfaceGlassBorder, dockShape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // Reset Button (>= 48.dp hit target)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.structuralSlateMuted)
                        .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(8.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Reset comparison to step 1",
                            role = Role.Button,
                            onClick = onResetRace
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "↺ Reset",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // Step Backward Nudger (>= 48.dp hit target)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.structuralSlateMuted)
                        .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(8.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Step backward one tick",
                            role = Role.Button,
                            onClick = onStepBackward
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "⏮ Step",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // Play / Pause Toggle Button (Hero Action, >= 48.dp hit target)
                val playButtonBg by animateColorAsState(
                    targetValue = if (isPlaying) colors.coralFlame else colors.electricVioletBright,
                    animationSpec = tween(durationMillis = 200),
                    label = "playButtonBg"
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(playButtonBg)
                        .unravelAccessibleClick(
                            contentDescription = if (isPlaying) "Pause comparison" else "Start comparison",
                            role = Role.Button,
                            stateDescription = if (isPlaying) "Playing" else "Paused",
                            onClick = onTogglePlayPause
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isPlaying) "⏸ Pause" else "▶ Run",
                        style = typography.pillLabelAccessible.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // Step Forward Nudger (>= 48.dp hit target)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.structuralSlateMuted)
                        .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(8.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Step forward one tick",
                            role = Role.Button,
                            onClick = onStepForward
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Step ⏭",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // Speed Multiplier Pill (>= 48.dp hit target)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.structuralSlateMuted)
                        .border(1.dp, colors.neonMint.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Comparison playback speed ${playbackSpeed}x. Tap to change speed.",
                            role = Role.Button,
                            onClick = onCycleSpeed
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${playbackSpeed}x",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.neonMint,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

@Preview(name = "RaceModeScreen - Portrait", showBackground = true, backgroundColor = 0xFF0B0E14, widthDp = 360, heightDp = 640)
@Composable
private fun RaceModeScreenPortraitPreview() {
    UnravelTheme {
        RaceModeScreen(
            uiState = RaceModeUiState(
                algorithmA = AlgorithmId.BUBBLE_SORT,
                algorithmB = AlgorithmId.QUICK_SORT,
                stepIndexA = 4,
                stepIndexB = 12,
                comparisonDelta = 8,
                mutationDelta = -2,
                isDiverged = false
            ),
            onIntent = {},
            onNavigateBack = {}
        )
    }
}

@Preview(name = "RaceModeScreen - Landscape", showBackground = true, backgroundColor = 0xFF0B0E14, widthDp = 720, heightDp = 360)
@Composable
private fun RaceModeScreenLandscapePreview() {
    UnravelTheme {
        RaceModeScreen(
            uiState = RaceModeUiState(
                algorithmA = AlgorithmId.BUBBLE_SORT,
                algorithmB = AlgorithmId.QUICK_SORT,
                stepIndexA = 10,
                stepIndexB = 25,
                comparisonDelta = 15,
                mutationDelta = 6,
                isDiverged = true,
                isRaceFinished = true,
                winnerAlgorithmId = AlgorithmId.QUICK_SORT
            ),
            onIntent = {},
            onNavigateBack = {}
        )
    }
}
