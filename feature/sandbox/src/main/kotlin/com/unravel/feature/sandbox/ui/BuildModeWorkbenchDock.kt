package com.unravel.feature.sandbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.SandboxCategory
import com.unravel.feature.sandbox.model.BuildGridTool
import com.unravel.feature.sandbox.model.SandboxIntent
import com.unravel.feature.sandbox.model.SandboxUiState
import com.unravel.feature.sandbox.model.TopicGuideTab
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Pure pedagogical preset tagger for [BuildModeWorkbenchDock] (WP-75 / JC-47).
 */
object BuildPresetLabeler {
    fun labelFor(category: SandboxCategory, preset: InputPreset): String = when (category) {
        SandboxCategory.ARRAY_POINTER -> when (preset) {
            InputPreset.RANDOM -> "Random"
            InputPreset.NEARLY_SORTED -> "Nearly Sorted · Best"
            InputPreset.REVERSED -> "Reversed · Worst O(n²)"
            InputPreset.DUPLICATES -> "Duplicates · Stability"
        }
        SandboxCategory.HIERARCHICAL_TREE -> when (preset) {
            InputPreset.RANDOM -> "Balanced"
            InputPreset.NEARLY_SORTED -> "Sorted · Skewed O(n)"
            InputPreset.REVERSED -> "Zig-Zag · Double Rot"
            InputPreset.DUPLICATES -> "Standard Set"
        }
        SandboxCategory.LINKED_STACK_QUEUE -> when (preset) {
            InputPreset.RANDOM -> "Standard Chain"
            InputPreset.NEARLY_SORTED -> "Early Cycle"
            InputPreset.REVERSED -> "No Cycle · Null Tail"
            InputPreset.DUPLICATES -> "Late Cycle"
        }
        SandboxCategory.SPATIAL_GRID_GRAPH -> when (preset) {
            InputPreset.RANDOM -> "Wall Barrier"
            InputPreset.NEARLY_SORTED -> "Open Field"
            InputPreset.REVERSED -> "U-Wall Trap"
            InputPreset.DUPLICATES -> "Swamp · Weight 3x"
        }
    }

    fun labelFor(category: SandboxCategory, preset: InputPreset, lens: ExperienceLens): String =
        if (lens == ExperienceLens.TECHNICAL_CODE) {
            labelFor(category, preset)
        } else {
            when (category) {
                SandboxCategory.ARRAY_POINTER -> when (preset) {
                    InputPreset.RANDOM -> "Mixed"
                    InputPreset.NEARLY_SORTED -> "Almost Ordered"
                    InputPreset.REVERSED -> "Backwards · Hardest"
                    InputPreset.DUPLICATES -> "Repeated Numbers"
                }
                SandboxCategory.HIERARCHICAL_TREE -> when (preset) {
                    InputPreset.RANDOM -> "Balanced"
                    InputPreset.NEARLY_SORTED -> "In Order · Tall Line"
                    InputPreset.REVERSED -> "Zig-Zag · Double Tilt"
                    InputPreset.DUPLICATES -> "Standard Set"
                }
                SandboxCategory.LINKED_STACK_QUEUE -> when (preset) {
                    InputPreset.RANDOM -> "Standard Chain"
                    InputPreset.NEARLY_SORTED -> "Early Loop"
                    InputPreset.REVERSED -> "No Loop · Open End"
                    InputPreset.DUPLICATES -> "Late Loop"
                }
                SandboxCategory.SPATIAL_GRID_GRAPH -> when (preset) {
                    InputPreset.RANDOM -> "Wall Barrier"
                    InputPreset.NEARLY_SORTED -> "Open Field"
                    InputPreset.REVERSED -> "U-Wall Trap"
                    InputPreset.DUPLICATES -> "Mud · 3x Cost"
                }
            }
        }
}

/**
 * Zone 6 BUILD Mode Workbench Dock (WP-75 / JC-47).
 * Replaces the playback scrubber in BUILD mode with pedagogical preset chips,
 * category-specific tactile mutators across all 4 sandbox categories, and a `[▶ Unravel]` CTA.
 */
@Composable
fun BuildModeWorkbenchDock(
    state: SandboxUiState,
    onIntent: (SandboxIntent) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val glass = UnravelTheme.glass
    var insertSeed by remember { mutableIntStateOf(35) }

    val dockShape = RoundedCornerShape(16.dp)
    val hazeModifier = if (hazeState != null) {
        Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = glass.toHazeBlurStyle())
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(hazeModifier)
            .clip(dockShape)
            .background(colors.surfaceGlass)
            .border(1.dp, colors.surfaceGlassBorder, dockShape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: Pedagogical Preset Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InputPreset.entries.forEach { preset ->
                    val isSelected = preset == state.activePreset
                    WorkbenchChip(
                        label = BuildPresetLabeler.labelFor(state.category, preset, state.experienceLens),
                        selected = isSelected,
                        onClick = { onIntent(SandboxIntent.ResetDataset(preset)) }
                    )
                }
            }

            // Row 2: Structure-Specific Mutator Toolbar + [▶ Unravel] CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (state.category) {
                        SandboxCategory.ARRAY_POINTER -> {
                            WorkbenchActionPill("- Bar") { onIntent(SandboxIntent.DirectEditRemoveArrayElement) }
                            WorkbenchActionPill("+ Bar") { onIntent(SandboxIntent.DirectEditAddArrayElement) }
                            if (state.algorithmId == AlgorithmId.BINARY_SEARCH || state.algorithmId == AlgorithmId.TWO_POINTERS) {
                                WorkbenchActionPill("Target -5") { onIntent(SandboxIntent.DirectEditAdjustTarget(-5)) }
                                WorkbenchActionPill("Target +5") { onIntent(SandboxIntent.DirectEditAdjustTarget(5)) }
                            }
                        }
                        SandboxCategory.HIERARCHICAL_TREE -> {
                            WorkbenchActionPill("+ Insert $insertSeed") {
                                onIntent(SandboxIntent.DirectEditInsertTreeNode(insertSeed))
                                insertSeed = (insertSeed + 17) % 85 + 10
                            }
                            Text(
                                text = "Tap node to delete",
                                style = typography.captionAccessible.copy(color = colors.textTelemetry)
                            )
                        }
                        SandboxCategory.LINKED_STACK_QUEUE -> {
                            WorkbenchActionPill("+ Push") {
                                onIntent(SandboxIntent.DirectEditPushLinkedNode(insertSeed))
                                insertSeed = (insertSeed + 13) % 85 + 10
                            }
                            WorkbenchActionPill("- Pop") { onIntent(SandboxIntent.DirectEditPopLinkedNode) }
                            if (state.algorithmId == AlgorithmId.FLOYD_CYCLE) {
                                WorkbenchActionPill("No Cycle") { onIntent(SandboxIntent.DirectEditSetCycleEntry(null)) }
                            }
                        }
                        SandboxCategory.SPATIAL_GRID_GRAPH -> {
                            BuildGridTool.entries.forEach { tool ->
                                WorkbenchChip(
                                    label = tool.label,
                                    selected = state.buildGridTool == tool,
                                    onClick = { onIntent(SandboxIntent.SelectBuildGridTool(tool)) }
                                )
                            }
                        }
                    }
                }

                // Contextual [?] How-to-Use help button (>= 48.dp hit target, jumps straight to Guide Tab 2)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.electricVioletDeep.copy(alpha = 0.35f))
                        .border(1.dp, colors.electricVioletBright, RoundedCornerShape(10.dp))
                        .unravelAccessibleClick(
                            contentDescription = "How Try mode works",
                            role = Role.Button,
                            onClick = { onIntent(SandboxIntent.OpenTopicGuide(TopicGuideTab.HOW_TO_USE)) }
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "?",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                // Primary NeonMint CTA: Commit & Unravel
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.neonMint)
                        .unravelAccessibleClick(
                            contentDescription = "Run step-by-step animation with your custom input",
                            role = Role.Button,
                            onClick = { onIntent(SandboxIntent.CommitBuildAndUnravel) }
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "▶ Unravel",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.canvasVoid,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkbenchChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) colors.electricVioletDeep else colors.structuralSlateMuted)
            .border(1.dp, if (selected) colors.electricVioletBright else colors.surfaceGlassBorder, shape)
            .unravelAccessibleClick(
                contentDescription = label,
                role = Role.Tab,
                stateDescription = if (selected) "Selected" else "Not selected",
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typography.pillLabelAccessible.copy(
                color = if (selected) colors.textPrimary else colors.textTelemetry,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun WorkbenchActionPill(
    label: String,
    onClick: () -> Unit
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(colors.structuralSlate)
            .border(1.dp, colors.surfaceGlassBorder, shape)
            .unravelAccessibleClick(
                contentDescription = label,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typography.pillLabelAccessible.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1
        )
    }
}
