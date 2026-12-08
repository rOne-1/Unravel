package com.unravel.core.designsystem.accessibility

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unravel.core.designsystem.theme.UnravelTheme

/**
 * WP-97: Shared `[Aa]` Display, Language & Accessibility Quick-Settings Sheet
 * placed in `:core:design-system` (SP-2 / SP-3) for uniform reuse across
 * `SandboxScreen`, `SkillMapScreen`, and `RaceModeScreen`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessibilityQuickSettingsSheet(
    isEverydayLens: Boolean,
    calmMotionEnabled: Boolean,
    colorBlindSymbolsEnabled: Boolean,
    hapticsEnabled: Boolean,
    onSelectEverydayLens: (Boolean) -> Unit,
    onToggleCalmMotion: (Boolean) -> Unit,
    onToggleColorBlindSymbols: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val systemScale = CalmMotion.rememberSystemAnimatorDurationScale()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvasVoid,
        contentColor = colors.textPrimary,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "DISPLAY, LANGUAGE & ACCESSIBILITY",
                    style = typography.captionAccessible.copy(
                        color = colors.electricVioletBright,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Tailor Unravel to how you learn best",
                    style = typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // 1. Explanation Style Picker
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceGlass)
                    .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Explanation Style",
                        style = typography.storyCardHeadline.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StyleChoiceCard(
                            title = "Everyday English",
                            subtitle = "Concept first, no coding jargon",
                            selected = isEverydayLens,
                            onClick = { onSelectEverydayLens(true) },
                            modifier = Modifier.weight(1f)
                        )
                        StyleChoiceCard(
                            title = "Technical & Code",
                            subtitle = "CS terms, Big-O & live code",
                            selected = !isEverydayLens,
                            onClick = { onSelectEverydayLens(false) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Calm Motion Toggle
            AccessibilityToggleRow(
                title = "Calm Motion (Reduced Animation)",
                subtitle = if (systemScale <= 0f) {
                    "Automatically active because Android Remove Animations is enabled."
                } else {
                    "Flattens swap arcs and softens motion for visual comfort."
                },
                checked = calmMotionEnabled || systemScale <= 0f,
                onToggle = { onToggleCalmMotion(!calmMotionEnabled) }
            )

            // 3. Color-Blind Symbols Toggle
            AccessibilityToggleRow(
                title = "Color-Blind Symbols (✓ / ⇄)",
                subtitle = "Shows checkmark, swap, and dashed markers alongside colors.",
                checked = colorBlindSymbolsEnabled,
                onToggle = { onToggleColorBlindSymbols(!colorBlindSymbolsEnabled) }
            )

            // 4. Tactile Haptics Toggle
            AccessibilityToggleRow(
                title = "Tactile Haptics",
                subtitle = "Gentle vibration cues on steps, swaps, and checkpoints.",
                checked = hapticsEnabled,
                onToggle = { onToggleHaptics(!hapticsEnabled) }
            )

            // Done CTA
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.neonMint)
                    .unravelAccessibleClick(
                        contentDescription = "Done with display and accessibility settings",
                        role = Role.Button,
                        onClick = onDismiss
                    )
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Done",
                    style = typography.pillLabelAccessible.copy(
                        color = colors.canvasVoid,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun StyleChoiceCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.electricVioletDeep else colors.structuralSlateMuted)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.electricVioletBright else colors.surfaceGlassBorder,
                shape = shape
            )
            .unravelAccessibleClick(
                contentDescription = "$title explanation style: $subtitle",
                role = Role.Tab,
                stateDescription = if (selected) "Selected" else "Not selected",
                onClick = onClick
            )
            .padding(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                style = typography.pillLabelAccessible.copy(
                    color = if (selected) colors.textPrimary else colors.textTelemetry,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = subtitle,
                style = typography.captionAccessible.copy(color = colors.textTelemetry)
            )
        }
    }
}

@Composable
private fun AccessibilityToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceGlass)
            .border(1.dp, colors.surfaceGlassBorder, shape)
            .unravelAccessibleClick(
                contentDescription = title,
                role = Role.Switch,
                stateDescription = if (checked) "On" else "Off",
                onClick = onToggle
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = typography.storyCardHeadline.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Text(
                text = subtitle,
                style = typography.captionAccessible.copy(color = colors.textTelemetry)
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (checked) colors.neonMint else colors.structuralSlateMuted)
                .border(
                    1.dp,
                    if (checked) colors.neonMint else colors.surfaceGlassBorder,
                    RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                style = typography.pillLabelAccessible.copy(
                    color = if (checked) colors.canvasVoid else colors.textTelemetry,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}
