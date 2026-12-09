package com.unravel.core.designsystem.accessibility

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.theme.UnravelMotionConstants

/**
 * WP-92 / JC-64: Global CompositionLocal indicating whether Calm Motion (reduced animation)
 * is enabled by user preference. Defaults to false (standard spring physics unless system
 * Remove Animations / ANIMATOR_DURATION_SCALE == 0f is active).
 */
val LocalCalmMotion = compositionLocalOf { false }

/**
 * WP-92 / JC-63: Global CompositionLocal indicating whether non-color geometric symbols
 * (✓ locked markers, ⇄ swap/mutation markers, dashed borders) are rendered alongside color.
 * Enabled by default so color-vision-deficient learners get immediate clarity.
 */
val LocalColorBlindSymbols = compositionLocalOf { true }

/**
 * WP-92: Global CompositionLocal indicating whether tactile haptic cues are enabled.
 */
val LocalHapticsEnabled = compositionLocalOf { true }

/**
 * Canonical accessibility floor tokens enforced across Unravel V3.
 */
object UnravelAccessibilityTokens {
    val MinTouchTargetDp: Dp = 48.dp
    val MinInteractiveFontSize = 12.sp
    val StoryCardBodyFontSize = 14.sp
    val StoryCardBodyLineHeight = 21.sp
}

/**
 * WP-92: Shared accessible interaction modifier guaranteeing >= 48.dp x 48.dp touch bounds
 * via [minimumInteractiveComponentSize], explicit [Role], [contentDescription], optional
 * [stateDescription], and [enabled] semantics even when inner visual pills are 28.dp-36.dp.
 */
fun Modifier.unravelAccessibleClick(
    contentDescription: String,
    role: Role = Role.Button,
    stateDescription: String? = null,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onClick: () -> Unit
): Modifier = this
    .minimumInteractiveComponentSize()
    .semantics(mergeDescendants = true) {
        this.contentDescription = contentDescription
        this.role = role
        if (stateDescription != null) {
            this.stateDescription = stateDescription
        }
    }
    .clickable(
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick
    )
    .defaultMinSize(
        minWidth = UnravelAccessibilityTokens.MinTouchTargetDp,
        minHeight = UnravelAccessibilityTokens.MinTouchTargetDp
    )

/**
 * WP-92 / JC-64: Reduced-motion & system Remove Animations physics resolver.
 */
object CalmMotion {
    const val CALM_DAMPING_RATIO: Float = 1.0f
    const val CALM_STIFFNESS: Float = 600f
    const val CALM_MAX_DURATION_MS: Int = 140

    fun isCalmActive(
        userPref: Boolean,
        systemAnimatorDurationScale: Float = 1f
    ): Boolean = userPref || systemAnimatorDurationScale <= 0f

    fun <T> resolveSpatialSpec(
        userPref: Boolean,
        systemAnimatorDurationScale: Float = 1f,
        visibilityThreshold: T? = null
    ): FiniteAnimationSpec<T> = when {
        systemAnimatorDurationScale <= 0f -> snap()
        userPref -> spring(
            dampingRatio = CALM_DAMPING_RATIO,
            stiffness = CALM_STIFFNESS,
            visibilityThreshold = visibilityThreshold
        )
        else -> spring(
            dampingRatio = UnravelMotionConstants.DAMPING_RATIO_SPATIAL,
            stiffness = UnravelMotionConstants.STIFFNESS_SPATIAL,
            visibilityThreshold = visibilityThreshold
        )
    }

    fun resolveDurationMs(
        standardMs: Int,
        userPref: Boolean,
        systemAnimatorDurationScale: Float = 1f
    ): Int = when {
        systemAnimatorDurationScale <= 0f -> 0
        userPref -> standardMs.coerceAtMost(CALM_MAX_DURATION_MS)
        else -> standardMs
    }

    fun resolveArcHeight(
        standardArcHeightPx: Float,
        calmActive: Boolean
    ): Float = if (calmActive) 0f else standardArcHeightPx

    @Composable
    fun rememberSystemAnimatorDurationScale(): Float {
        val context = LocalContext.current
        return remember(context) {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                )
            }.getOrDefault(1f)
        }
    }

    @Composable
    fun isEffectiveCalmMotion(): Boolean {
        val userPref = LocalCalmMotion.current
        val systemScale = rememberSystemAnimatorDurationScale()
        return isCalmActive(userPref = userPref, systemAnimatorDurationScale = systemScale)
    }

    @Composable
    fun <T> rememberSpatialSpec(visibilityThreshold: T? = null): FiniteAnimationSpec<T> {
        val userPref = LocalCalmMotion.current
        val systemScale = rememberSystemAnimatorDurationScale()
        return remember(userPref, systemScale, visibilityThreshold) {
            resolveSpatialSpec(
                userPref = userPref,
                systemAnimatorDurationScale = systemScale,
                visibilityThreshold = visibilityThreshold
            )
        }
    }
}
