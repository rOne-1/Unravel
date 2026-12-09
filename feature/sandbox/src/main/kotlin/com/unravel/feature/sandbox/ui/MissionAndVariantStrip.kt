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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.unravel.core.canvasrenderer.stack.CallStackBreadcrumbStrip
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.VisualStructureState
import com.unravel.feature.sandbox.model.SandboxMode
import com.unravel.feature.sandbox.model.SandboxUiState

/**
 * Pure mission goal & telemetry formatter for Zone 2 [MissionAndVariantStrip] (WP-73 / JC-46).
 */
object MissionBannerFormatter {
    fun formatGoalReadout(state: SandboxUiState): String {
        val isEveryday = state.experienceLens == ExperienceLens.EVERYDAY
        if (state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO) {
            return if (isEveryday) {
                "Correct: ${state.challengeAttemptsCorrect} of ${state.challengeAttemptsTotal} (${state.decisionSyncPercent}%)"
            } else {
                "DECISIONS: ${state.challengeAttemptsCorrect}/${state.challengeAttemptsTotal} (${state.decisionSyncPercent}% SYNC)"
            }
        }
        val frame = state.currentFrame
        val phase = frame?.narrative?.phaseTitle.orEmpty()
        val arrayTarget = (frame?.structureState as? VisualStructureState.ArrayState)?.targetValue
        val metrics = frame?.metrics
        return when {
            arrayTarget != null -> if (isEveryday) {
                "Goal: Find $arrayTarget · Step ${state.currentFrameIndex + 1} of ${maxOf(1, state.totalFrames)}"
            } else {
                "GOAL: TARGET = $arrayTarget · STEP ${state.currentFrameIndex + 1}/${maxOf(1, state.totalFrames)}"
            }
            phase.isNotBlank() -> phase
            metrics != null -> if (isEveryday) {
                "Checks: ${metrics.comparisons} · Swaps: ${metrics.swaps}"
            } else {
                "CMP: ${metrics.comparisons} · SWAPS: ${metrics.swaps}"
            }
            else -> if (isEveryday) {
                state.conceptBlueprint.everydaySubtitle.ifBlank { state.conceptBlueprint.tagline }
            } else {
                state.conceptBlueprint.tagline
            }
        }
    }
}

/**
 * Zone 2 non-occluding strip displaying the concrete Mission Goal / PREDICT telemetry,
 * selectable sub-variant pills (`availableVariants.size > 1`), and compact [CallStackBreadcrumbStrip].
 */
@Composable
fun MissionAndVariantStrip(
    state: SandboxUiState,
    onSelectVariant: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Row 1: Mission Goal Pill + Optional Sub-Variant Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isPredict = state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO
            val goalBorder = if (isPredict) colors.electricVioletBright else colors.neonMint.copy(alpha = 0.55f)
            val goalTextColor = if (isPredict) colors.electricVioletBright else colors.neonMint

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceGlass)
                    .border(1.dp, goalBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = MissionBannerFormatter.formatGoalReadout(state),
                    style = typography.captionAccessible.copy(
                        color = goalTextColor,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (state.availableVariants.size > 1) {
                state.availableVariants.forEach { variant ->
                    val isSelected = variant.variantId == state.activeVariantId
                    val pillShape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .clip(pillShape)
                            .background(if (isSelected) colors.electricVioletDeep else colors.structuralSlateMuted)
                            .border(
                                1.dp,
                                if (isSelected) colors.electricVioletBright else colors.surfaceGlassBorder,
                                pillShape
                            )
                            .unravelAccessibleClick(
                                contentDescription = "${variant.label} variant",
                                role = Role.Tab,
                                stateDescription = if (isSelected) "Selected" else "Not selected",
                                onClick = { onSelectVariant(variant.variantId) }
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = variant.label,
                            style = typography.pillLabelAccessible.copy(
                                color = if (isSelected) colors.textPrimary else colors.textTelemetry,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Row 2: Compact CallStackBreadcrumbStrip (only when recursion stack is active)
        val callStack = state.currentFrame?.callStack
        if (!callStack.isNullOrEmpty()) {
            CallStackBreadcrumbStrip(
                callStack = callStack,
                maxRecursionDepth = maxOf(callStack.size, state.currentFrame.metrics.maxRecursionDepth),
                experienceLens = state.experienceLens
            )
        }
    }
}
