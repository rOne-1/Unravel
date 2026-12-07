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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.theme.UnravelTheme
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
    hazeState: HazeState? = null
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

    Box(
        modifier = modifier
            .fillMaxWidth()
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
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (diagnosticError != null) "DIAGNOSTIC"
                        else if (isPredictMode && hasExpectedAction) "PREDICT"
                        else StepCategoryBadgeFormatter.labelFor(narrative.category),
                        style = typography.hudMicroLabel.copy(
                            color = badgeAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        )
                    )
                }

                Text(
                    text = primaryText,
                    style = typography.bodyMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    ),
                    maxLines = if (isExpanded) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                // FULL / BRIEF Toggle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.structuralSlateMuted)
                        .clickable { onToggleExpanded() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isExpanded) "BRIEF" else "FULL",
                        style = typography.hudMicroLabel.copy(
                            color = colors.textTelemetry,
                            fontSize = 9.sp
                        )
                    )
                }
            }

            if ((isExpanded || diagnosticError != null) && secondaryText.isNotBlank()) {
                Text(
                    text = if (diagnosticError != null) "WHY: $secondaryText" else "WHY: $secondaryText",
                    style = typography.bodyMedium.copy(
                        color = if (diagnosticError != null) colors.coralFlame else colors.textTelemetry,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
