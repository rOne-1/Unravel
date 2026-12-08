package com.unravel.feature.sandbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.StepActionCategory
import com.unravel.core.engine.model.StepNarrative
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Pure badge label formatter for [StepActionCategory] in Zone 4 [StepReasoningCard].
 */
object StepCategoryBadgeFormatter {
    fun labelFor(category: StepActionCategory): String = when (category) {
        StepActionCategory.SETUP -> "SETUP"
        StepActionCategory.COMPARE -> "COMPARE"
        StepActionCategory.BRANCH -> "BRANCH"
        StepActionCategory.SWAP -> "SWAP"
        StepActionCategory.WRITE -> "WRITE"
        StepActionCategory.POINTER_ADVANCE -> "STEP"
        StepActionCategory.WINDOW_SLIDE -> "SLIDE"
        StepActionCategory.DIVIDE -> "DIVIDE"
        StepActionCategory.MERGE -> "MERGE"
        StepActionCategory.ROTATE -> "ROTATE"
        StepActionCategory.ENQUEUE_PUSH -> "PUSH"
        StepActionCategory.DEQUEUE_POP -> "POP"
        StepActionCategory.RELAX_EDGE -> "RELAX EDGE"
        StepActionCategory.BACKTRACK -> "BACKTRACK"
        StepActionCategory.INVARIANT_LOCKED -> "LOCKED"
        StepActionCategory.TERMINATED -> "COMPLETE"
    }
}

/**
 * Zone 4 Live Step Reasoning Card ("The Why HUD" — WP-73 / WP-76).
 * Displays the semantic [StepActionCategory] tag, concrete value-driven headline,
 * causal explanation (collapsible via `FULL / BRIEF`), and PREDICT prompts / causal diagnostics.
 */
@Composable
fun StepReasoningCard(
    narrative: StepNarrative,
    isExpanded: Boolean,
    isPredictMode: Boolean,
    hasExpectedAction: Boolean,
    diagnosticError: String?,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    experienceLens: ExperienceLens = ExperienceLens.EVERYDAY,
    stepIndex: Int = 0,
    totalFrames: Int = 0,
    announceLiveRegion: Boolean = true
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val glass = UnravelTheme.glass

    val badgeAccent = when {
        diagnosticError != null -> colors.coralFlame
        isPredictMode && hasExpectedAction -> colors.electricVioletBright
        narrative.category in setOf(StepActionCategory.SWAP, StepActionCategory.WRITE, StepActionCategory.ROTATE, StepActionCategory.BACKTRACK) -> colors.coralFlame
        narrative.category in setOf(StepActionCategory.INVARIANT_LOCKED, StepActionCategory.TERMINATED) -> colors.neonMint
        else -> colors.electricVioletBright
    }

    val cardBorder = when {
        diagnosticError != null -> colors.coralFlame
        isPredictMode && hasExpectedAction -> colors.electricVioletBright
        else -> colors.surfaceGlassBorder
    }

    val cardShape = RoundedCornerShape(14.dp)
    val hazeModifier = if (hazeState != null) {
        Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = glass.toHazeBlurStyle())
    } else {
        Modifier
    }

    val primaryText = when {
        diagnosticError != null -> "Check Rule Violation"
        isPredictMode && hasExpectedAction && !narrative.challengePrompt.isNullOrBlank() -> narrative.challengePrompt!!
        else -> narrative.headline.ifBlank { "Ready to unravel" }
    }

    val secondaryText = when {
        diagnosticError != null -> diagnosticError
        isPredictMode && hasExpectedAction -> "Select an action below or interact directly with the canvas."
        else -> narrative.causalReason
    }

    val isEveryday = experienceLens == ExperienceLens.EVERYDAY
    val badgeText = when {
        diagnosticError != null -> if (isEveryday) "Try Again" else "DIAGNOSTIC"
        isPredictMode && hasExpectedAction -> if (isEveryday) "Your Turn" else "PREDICT"
        isEveryday && totalFrames > 0 -> "Step ${stepIndex + 1} of $totalFrames"
        else -> StepCategoryBadgeFormatter.labelFor(narrative.category)
    }

    val liveRegionMod = if (announceLiveRegion) {
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(liveRegionMod)
            .then(hazeModifier)
            .clip(cardShape)
            .background(colors.surfaceGlass)
            .border(1.dp, cardBorder, cardShape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeAccent.copy(alpha = 0.2f))
                        .border(1.dp, badgeAccent.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = typography.captionAccessible.copy(
                            color = badgeAccent,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Text(
                    text = primaryText,
                    style = typography.storyCardHeadline.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = if (isExpanded) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                // FULL / BRIEF Toggle (>= 48.dp touch target)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.structuralSlateMuted)
                        .unravelAccessibleClick(
                            contentDescription = if (isExpanded) "Show brief step summary" else "Show full step explanation",
                            role = Role.Button,
                            stateDescription = if (isExpanded) "Expanded" else "Collapsed",
                            onClick = onToggleExpanded
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isExpanded) "Brief" else "Full",
                        style = typography.pillLabelAccessible.copy(color = colors.textTelemetry)
                    )
                }
            }

            if ((isExpanded || diagnosticError != null) && secondaryText.isNotBlank()) {
                Text(
                    text = if (isEveryday) secondaryText else "WHY: $secondaryText",
                    style = typography.storyCardBody.copy(
                        color = if (diagnosticError != null) colors.coralFlame else colors.textTelemetry
                    ),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
