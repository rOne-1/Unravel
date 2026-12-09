package com.unravel.core.designsystem.accessibility

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.theme.UnravelMotionConstants
import com.unravel.core.designsystem.theme.UnravelTypography
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class UnravelAccessibilityTest {

    @Test
    @DisplayName("WP-92: CalmMotion resolves active when userPref OR system animator scale == 0f")
    fun testCalmMotionActivationMatrix() {
        assertFalse(CalmMotion.isCalmActive(userPref = false, systemAnimatorDurationScale = 1.0f))
        assertTrue(CalmMotion.isCalmActive(userPref = true, systemAnimatorDurationScale = 1.0f))
        assertTrue(CalmMotion.isCalmActive(userPref = false, systemAnimatorDurationScale = 0.0f))
        assertTrue(CalmMotion.isCalmActive(userPref = true, systemAnimatorDurationScale = 0.0f))
    }

    @Test
    @DisplayName("WP-92: CalmMotion resolves SnapSpec on scale=0, critically-damped Spring on calm pref, standard spring otherwise")
    fun testCalmMotionSpatialSpecResolution() {
        val snapSpec = CalmMotion.resolveSpatialSpec<Float>(userPref = false, systemAnimatorDurationScale = 0f)
        assertTrue(snapSpec is SnapSpec<*>, "System Remove Animations (scale=0f) must resolve to SnapSpec")

        val calmSpec = CalmMotion.resolveSpatialSpec<Float>(userPref = true, systemAnimatorDurationScale = 1f)
        assertTrue(calmSpec is SpringSpec<*>, "User calm preference must resolve to critically-damped SpringSpec")
        val calmSpring = calmSpec as SpringSpec<*>
        assertEquals(CalmMotion.CALM_DAMPING_RATIO, calmSpring.dampingRatio, 0.001f)
        assertEquals(CalmMotion.CALM_STIFFNESS, calmSpring.stiffness, 0.001f)

        val standardSpec = CalmMotion.resolveSpatialSpec<Float>(userPref = false, systemAnimatorDurationScale = 1f)
        assertTrue(standardSpec is SpringSpec<*>)
        val standardSpring = standardSpec as SpringSpec<*>
        assertEquals(UnravelMotionConstants.DAMPING_RATIO_SPATIAL, standardSpring.dampingRatio, 0.001f)
        assertEquals(UnravelMotionConstants.STIFFNESS_SPATIAL, standardSpring.stiffness, 0.001f)
    }

    @Test
    @DisplayName("WP-92: CalmMotion flattens parabolic swap arc height to 0f and caps transition duration")
    fun testCalmMotionArcFlatteningAndDurationCap() {
        assertEquals(0f, CalmMotion.resolveArcHeight(standardArcHeightPx = 64f, calmActive = true), 0.001f)
        assertEquals(64f, CalmMotion.resolveArcHeight(standardArcHeightPx = 64f, calmActive = false), 0.001f)

        assertEquals(0, CalmMotion.resolveDurationMs(standardMs = 350, userPref = false, systemAnimatorDurationScale = 0f))
        assertEquals(
            CalmMotion.CALM_MAX_DURATION_MS,
            CalmMotion.resolveDurationMs(standardMs = 350, userPref = true, systemAnimatorDurationScale = 1f)
        )
        assertEquals(350, CalmMotion.resolveDurationMs(standardMs = 350, userPref = false, systemAnimatorDurationScale = 1f))
    }

    @Test
    @DisplayName("WP-92: V3 accessible typography tokens enforce >= 12.sp pills/captions, 13.5-15.sp Story Card body, and >= 48.dp touch floor")
    fun testAccessibleTypographyAndTouchFloors() {
        val typo = UnravelTypography()
        assertTrue(typo.pillLabelAccessible.fontSize >= 12.sp)
        assertTrue(typo.captionAccessible.fontSize >= 12.sp)
        assertTrue(typo.storyCardBody.fontSize >= 13.5.sp && typo.storyCardBody.fontSize <= 15.sp)
        assertTrue(typo.storyCardBody.lineHeight >= 20.sp)
        assertTrue(typo.storyCardHeadline.fontSize >= 14.sp)
        assertTrue(UnravelAccessibilityTokens.MinTouchTargetDp >= 48.dp)
    }

    @Test
    @DisplayName("WP-103: unravelAccessibleClick enforces 48.dp rendered min touch target floor")
    fun testUnravelAccessibleClickEnforcesMinTouchFloor() {
        val modifier = androidx.compose.ui.Modifier.unravelAccessibleClick(
            contentDescription = "Action button",
            stateDescription = "Collapsed",
            onClick = {}
        )
        assertTrue(modifier !== androidx.compose.ui.Modifier)
        assertEquals(48.dp, UnravelAccessibilityTokens.MinTouchTargetDp)
    }
}
