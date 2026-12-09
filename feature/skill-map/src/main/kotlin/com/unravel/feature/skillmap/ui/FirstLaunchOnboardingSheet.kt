package com.unravel.feature.skillmap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme

/**
 * Pure descriptor for each slide of [FirstLaunchOnboardingSheet] (WP-77 / DEFECT-BETA-004).
 */
data class OnboardingSlideSpec(
    val index: Int,
    val eyebrow: String,
    val title: String,
    val body: String
)

object OnboardingSlides {
    val EVERYDAY: List<OnboardingSlideSpec> = listOf(
        OnboardingSlideSpec(
            index = 0,
            eyebrow = "01 · VISUAL INTUITION",
            title = "Untangle Ideas Visually",
            body = "Every topic in Unravel runs as a clear step-by-step ribbon. Scrub through decisions, see what changes, and learn why each move happens."
        ),
        OnboardingSlideSpec(
            index = 1,
            eyebrow = "02 · THREE WAYS TO PRACTICE",
            title = "Three Ways to Practice",
            body = "Watch steps through with plain Why explanations · Try lets you reshape inputs & test tricky cases · Decide lets you pick the next move yourself."
        ),
        OnboardingSlideSpec(
            index = 2,
            eyebrow = "03 · START HERE",
            title = "Start at Group 01 · Two Pointers",
            body = "Follow the guided Learning Path from Lists through Decision Trees and Map Routes, or unlock all 14 topics right away to explore freely."
        )
    )

    val ALL: List<OnboardingSlideSpec> = listOf(
        OnboardingSlideSpec(
            index = 0,
            eyebrow = "01 · VISUAL INTUITION",
            title = "Untangle Algorithms Visually",
            body = "Every algorithm in Unravel runs as a deterministic step-by-step ribbon. Scrub through decisions, inspect live variables, and see why each move happens."
        ),
        OnboardingSlideSpec(
            index = 1,
            eyebrow = "02 · ACTIVE MASTERY",
            title = "Three Modes of Mastery",
            body = "LEARN watches & scrubs with live Why explanations · BUILD reshapes inputs & stress-tests worst cases · PREDICT lets you make the algorithm's next decision yourself."
        ),
        OnboardingSlideSpec(
            index = 2,
            eyebrow = "03 · START HERE",
            title = "Start at Cluster 01 · Two Pointers",
            body = "Follow the guided DAG from Arrays through Trees and Pathfinding, or unlock all 14 algorithms immediately to explore freely."
        )
    )

    fun forLens(isEverydayLens: Boolean): List<OnboardingSlideSpec> =
        if (isEverydayLens) EVERYDAY else ALL
}

/**
 * 3-Slide Interactive First-Launch Onboarding Sheet (WP-77 / DEFECT-BETA-004).
 * Auto-launches when `hasCompletedOnboarding == false`, and can be re-opened via `[?]` in the Skill Map HUD.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirstLaunchOnboardingSheet(
    onBeginFirstConcept: () -> Unit,
    onUnlockAllAndExplore: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    isEverydayLens: Boolean = true,
    onSelectEverydayLens: (Boolean) -> Unit = {}
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var currentSlide by remember { mutableIntStateOf(0) }
    val slides = OnboardingSlides.forLens(isEverydayLens)
    val slide = slides[currentSlide]

    ModalBottomSheet(
        onDismissRequest = onSkip,
        sheetState = sheetState,
        containerColor = colors.canvasVoid,
        contentColor = colors.textPrimary,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar: Eyebrow + Skip (>= 48.dp touch target)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = slide.eyebrow,
                    style = typography.captionAccessible.copy(
                        color = colors.neonMint,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Skip welcome tour",
                            role = Role.Button,
                            onClick = onSkip
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Skip",
                        style = typography.pillLabelAccessible.copy(
                            color = colors.textTelemetry,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            // Visual Header per Slide (Slide 2 includes interactive Explanation Style Picker)
            when (currentSlide) {
                0 -> SplitRibbonVisualCard(
                    violet = colors.electricVioletBright,
                    mint = colors.neonMint,
                    coral = colors.coralFlame,
                    surface = colors.surfaceGlass,
                    border = colors.surfaceGlassBorder
                )
                1 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThreeModesVisualCard(isEverydayLens = isEverydayLens)
                    OnboardingStylePicker(
                        isEverydayLens = isEverydayLens,
                        onSelectEverydayLens = onSelectEverydayLens
                    )
                }
                else -> ClusterZeroOnePreviewCard(isEverydayLens = isEverydayLens)
            }

            // Title & Description
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = slide.title,
                    style = typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                )
                Text(
                    text = slide.body,
                    style = typography.bodyMedium.copy(
                        color = colors.textTelemetry,
                        lineHeight = 20.sp
                    )
                )
            }

            // Slide Indicator Dots (accessible >= 48.dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                slides.forEachIndexed { idx, _ ->
                    Box(
                        modifier = Modifier
                            .unravelAccessibleClick(
                                contentDescription = "Go to tour slide ${idx + 1} of ${slides.size}",
                                role = Role.Tab,
                                stateDescription = if (idx == currentSlide) "Current slide" else "Slide ${idx + 1}",
                                onClick = { currentSlide = idx }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (idx == currentSlide) 10.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx == currentSlide) colors.neonMint else colors.structuralSlateMuted
                                )
                        )
                    }
                }
            }

            // Action Footer (>= 48.dp touch targets)
            if (currentSlide < slides.lastIndex) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentSlide > 0) {
                        Box(
                            modifier = Modifier
                                .weight(0.4f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceGlass)
                                .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                                .unravelAccessibleClick(
                                    contentDescription = "Previous slide",
                                    role = Role.Button,
                                    onClick = { currentSlide -= 1 }
                                )
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "← Back",
                                style = typography.pillLabelAccessible.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.electricVioletBright)
                            .unravelAccessibleClick(
                                contentDescription = "Next slide",
                                role = Role.Button,
                                onClick = { currentSlide += 1 }
                            )
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Next →",
                            style = typography.pillLabelAccessible.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.neonMint)
                            .unravelAccessibleClick(
                                contentDescription = "Begin first concept Two Pointers",
                                role = Role.Button,
                                onClick = onBeginFirstConcept
                            )
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Begin First Concept →",
                            style = typography.pillLabelAccessible.copy(
                                color = colors.canvasVoid,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceGlass)
                            .border(1.dp, colors.electricVioletBright, RoundedCornerShape(12.dp))
                            .unravelAccessibleClick(
                                contentDescription = "Unlock all 14 topics for free exploration",
                                role = Role.Button,
                                onClick = onUnlockAllAndExplore
                            )
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🔓 Unlock All Topics (Free Explore)",
                            style = typography.pillLabelAccessible.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SplitRibbonVisualCard(
    violet: Color,
    mint: Color,
    coral: Color,
    surface: Color,
    border: Color
) {
    val path1 = remember { Path() }
    val path2 = remember { Path() }
    val path3 = remember { Path() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(surface)
            .border(1.dp, border, RoundedCornerShape(14.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f

            path1.reset()
            path1.moveTo(w * 0.08f, midY - 14f)
            path1.cubicTo(w * 0.32f, midY + 28f, w * 0.62f, midY - 26f, w * 0.92f, midY - 16f)

            path2.reset()
            path2.moveTo(w * 0.08f, midY)
            path2.cubicTo(w * 0.35f, midY - 24f, w * 0.65f, midY + 24f, w * 0.92f, midY)

            path3.reset()
            path3.moveTo(w * 0.08f, midY + 14f)
            path3.cubicTo(w * 0.38f, midY + 18f, w * 0.68f, midY - 18f, w * 0.92f, midY + 16f)

            drawPath(path1, violet, style = Stroke(width = 4.5f, cap = StrokeCap.Round))
            drawPath(path2, mint, style = Stroke(width = 4.5f, cap = StrokeCap.Round))
            drawPath(path3, coral, style = Stroke(width = 3.5f, cap = StrokeCap.Round))

            drawCircle(mint, radius = 6f, center = Offset(w * 0.92f, midY))
            drawCircle(violet, radius = 5f, center = Offset(w * 0.92f, midY - 16f))
            drawCircle(coral, radius = 5f, center = Offset(w * 0.92f, midY + 16f))
        }
    }
}

@Composable
private fun ThreeModesVisualCard(isEverydayLens: Boolean = true) {
    val colors = UnravelTheme.colors

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ModeSummaryTile(
            badge = if (isEverydayLens) "WATCH" else "LEARN",
            desc = if (isEverydayLens) "Scrub steps + Why card" else "Scrub steps + Why HUD",
            accent = colors.electricVioletBright,
            modifier = Modifier.weight(1f)
        )
        ModeSummaryTile(
            badge = if (isEverydayLens) "TRY" else "BUILD",
            desc = if (isEverydayLens) "Edit data & tricky cases" else "Edit data & worst cases",
            accent = colors.neonMint,
            modifier = Modifier.weight(1f)
        )
        ModeSummaryTile(
            badge = if (isEverydayLens) "DECIDE" else "PREDICT",
            desc = "Pick the next move",
            accent = colors.coralFlame,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ModeSummaryTile(
    badge: String,
    desc: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceGlass)
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = badge,
            style = typography.hudMicroLabel.copy(
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        )
        Text(
            text = desc,
            style = typography.hudMicroLabel.copy(
                color = colors.textPrimary,
                fontSize = 10.sp
            )
        )
    }
}

@Composable
private fun OnboardingStylePicker(
    isEverydayLens: Boolean,
    onSelectEverydayLens: (Boolean) -> Unit
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "CHOOSE YOUR EXPLANATION STYLE (CHANGE ANYTIME IN [Aa])",
            style = typography.captionAccessible.copy(
                color = colors.electricVioletBright,
                fontWeight = FontWeight.Bold
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(true, "Everyday English", "No coding needed · Recommended"),
                Triple(false, "Technical & Code", "CS terms, Big-O & live code")
            ).forEach { (everyday, title, subtitle) ->
                val selected = isEverydayLens == everyday
                val shape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(if (selected) colors.electricVioletDeep else colors.surfaceGlass)
                        .border(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) colors.neonMint else colors.surfaceGlassBorder,
                            shape
                        )
                        .unravelAccessibleClick(
                            contentDescription = "$title: $subtitle",
                            role = Role.Tab,
                            stateDescription = if (selected) "Selected" else "Not selected",
                            onClick = { onSelectEverydayLens(everyday) }
                        )
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
        }
    }
}

@Composable
private fun ClusterZeroOnePreviewCard(isEverydayLens: Boolean = true) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceGlass)
            .border(1.dp, colors.neonMint.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = if (isEverydayLens) "GROUP 01 · LIST · One smooth pass" else "CLUSTER 01 · ARRAY · O(n)",
            style = typography.captionAccessible.copy(
                color = colors.neonMint,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = "Two Pointers",
            style = typography.titleMedium.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = if (isEverydayLens) {
                "Move Left and Right inward from both ends to find a matching pair in one sweep."
            } else {
                "Converge L & R from both ends to eliminate O(n²) pairs in one linear sweep."
            },
            style = typography.captionAccessible.copy(
                color = colors.textTelemetry
            )
        )
    }
}
