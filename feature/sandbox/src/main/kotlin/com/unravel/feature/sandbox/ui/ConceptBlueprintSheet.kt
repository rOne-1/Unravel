package com.unravel.feature.sandbox.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.AlgorithmConceptBlueprint
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.SandboxCategory
import com.unravel.feature.sandbox.model.SandboxMode
import com.unravel.feature.sandbox.model.TopicGuideTab

/**
 * Pure structure-specific How-to-Use catalog powering Tab 2 of [TopicGuideSheet] (WP-95 / JC-60).
 * Always reachable regardless of whether inline mode tips were dismissed.
 */
object TopicHowToUseCatalog {
    data class ModeTutorial(
        val watchTip: String,
        val tryTouchTip: String,
        val tryDockTip: String,
        val decideTip: String
    )

    fun tutorialFor(category: SandboxCategory): ModeTutorial = when (category) {
        SandboxCategory.ARRAY_POINTER -> ModeTutorial(
            watchTip = "Tap Play to watch bars move step by step, or drag the timeline slider forward and backward to replay any moment.",
            tryTouchTip = "Drag any bar up or down to change its number, or drag one bar onto another to swap them.",
            tryDockTip = "Prefer taps? Use the + / - buttons and puzzle presets in the bottom Try dock, then tap Run.",
            decideTip = "At each checkpoint, tap Swap or Keep Order (or drag the highlighted marker) to predict the next move. Tap Show Hint anytime; 80%+ earns Mastery."
        )
        SandboxCategory.LINKED_STACK_QUEUE -> ModeTutorial(
            watchTip = "Tap Play or step forward to follow how links rewire, loops get caught, or items enter and leave the stack or queue.",
            tryTouchTip = "Tap any circle in the chain to move the loop connection (for Cycle Detection).",
            tryDockTip = "Use Add Item, Remove Item, or puzzle presets in the bottom Try dock, then tap Run.",
            decideTip = "Choose which item moves or links next using the bottom choice buttons or by tapping the highlighted circle. 80%+ earns Mastery."
        )
        SandboxCategory.HIERARCHICAL_TREE -> ModeTutorial(
            watchTip = "Tap Play or step forward to watch values travel down left/right branches and see tall trees rebalance themselves.",
            tryTouchTip = "Tap any circle on the tree to remove it and watch the structure reshape.",
            tryDockTip = "Use Add Number or choose Balanced / Skewed presets in the Try dock, then tap Run.",
            decideTip = "Tap the left or right branch (or use the bottom decision pills) to pick where the value goes next. 80%+ earns Mastery."
        )
        SandboxCategory.SPATIAL_GRID_GRAPH -> ModeTutorial(
            watchTip = "Tap Play to watch the search expand from Start (S) toward Goal (G) and highlight the shortest route.",
            tryTouchTip = "Tap or drag across grid squares to paint Walls, heavy Mud (3x cost), or move Start (S) and Goal (G).",
            tryDockTip = "Switch brush tools (Wall, Mud 3x, Move S, Move G) or load presets in the Try dock, then tap Run.",
            decideTip = "Tap the next waiting edge square (or pick from the bottom choice buttons) to expand the search yourself. 80%+ earns Mastery."
        )
    }
}

/**
 * Backward-compatible alias keeping existing callers compiling while routing to [TopicGuideSheet].
 */
@Composable
fun ConceptBlueprintSheet(
    blueprint: AlgorithmConceptBlueprint,
    onDismiss: () -> Unit,
    onLoadWorstCase: () -> Unit,
    modifier: Modifier = Modifier
) {
    TopicGuideSheet(
        blueprint = blueprint,
        activeTab = TopicGuideTab.THE_IDEA,
        experienceLens = ExperienceLens.EVERYDAY,
        hasDismissedModeTips = false,
        onSelectTab = {},
        onDismiss = onDismiss,
        onLoadWorstCase = onLoadWorstCase,
        onRestoreInlineModeTips = {},
        onOpenCodeDrawer = onDismiss,
        modifier = modifier
    )
}

/**
 * WP-95 / JC-60: Always-Available 3-Tab `[? Guide]` Hub (`The Idea` | `How to Use` | `CS & Code Bridge`).
 * Openable unlimited times from Zone 1 `[? Guide]` or contextual `[?]` dock buttons.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TopicGuideSheet(
    blueprint: AlgorithmConceptBlueprint,
    activeTab: TopicGuideTab,
    experienceLens: ExperienceLens,
    hasDismissedModeTips: Boolean,
    onSelectTab: (TopicGuideTab) -> Unit,
    onDismiss: () -> Unit,
    onLoadWorstCase: () -> Unit,
    onRestoreInlineModeTips: () -> Unit,
    onOpenCodeDrawer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEveryday = experienceLens == ExperienceLens.EVERYDAY
    val tutorial = TopicHowToUseCatalog.tutorialFor(blueprint.algorithmId.category)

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
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "TOPIC GUIDE · ${blueprint.algorithmId.title.uppercase()}",
                    style = typography.captionAccessible.copy(
                        color = colors.electricVioletBright,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                )
                Text(
                    text = if (isEveryday && blueprint.everydaySubtitle.isNotBlank()) {
                        blueprint.everydaySubtitle
                    } else {
                        blueprint.tagline
                    },
                    style = typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // 3-Tab Selector Bar (>= 48.dp hit targets, Role.Tab, stateDescription)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceGlass)
                    .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TopicGuideTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.electricVioletBright else Color.Transparent)
                            .unravelAccessibleClick(
                                contentDescription = "${tab.label} guide tab",
                                role = Role.Tab,
                                stateDescription = if (selected) "Selected" else "Not selected",
                                onClick = { onSelectTab(tab) }
                            )
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = typography.pillLabelAccessible.copy(
                                color = if (selected) colors.textPrimary else colors.textTelemetry,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 2
                        )
                    }
                }
            }

            when (activeTab) {
                TopicGuideTab.THE_IDEA -> {
                    // 1. Everyday Story / Analogy
                    Text(
                        text = if (isEveryday && blueprint.everydayAnalogy.isNotBlank()) {
                            blueprint.everydayAnalogy
                        } else {
                            blueprint.mentalModelAnalogy
                        },
                        style = typography.storyCardBody.copy(color = colors.textPrimary)
                    )

                    // 2. Golden Rule Visual Diagram + Plain Rule & Tie-Breaker
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceGlass)
                            .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProceduralInvariantDiagram(
                                category = blueprint.algorithmId.category,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                            )
                            Text(
                                text = if (isEveryday && blueprint.goldenRulePlain.isNotBlank()) {
                                    "THE GOLDEN RULE: ${blueprint.goldenRulePlain}"
                                } else {
                                    "INVARIANT: ${blueprint.coreInvariantRule}"
                                },
                                style = typography.storyCardBody.copy(
                                    color = colors.neonMint,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = if (isEveryday && blueprint.tieRulePlain.isNotBlank()) {
                                    "WHAT IF THERE'S A TIE? ${blueprint.tieRulePlain}"
                                } else {
                                    "TIE-BREAKER: ${blueprint.tieBreakerSummary}"
                                },
                                style = typography.captionAccessible.copy(color = colors.textTelemetry)
                            )
                        }
                    }

                    // 3. Speed Intuition
                    if (blueprint.speedIntuitionPlain.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.structuralSlateMuted)
                                .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "HOW FAST IS IT?",
                                    style = typography.captionAccessible.copy(
                                        color = colors.neonMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = blueprint.speedIntuitionPlain,
                                    style = typography.storyCardBody.copy(color = colors.textPrimary)
                                )
                            }
                        }
                    }

                    // 4. Accessible Color + Symbol Visual Key (FlowRow wraps cleanly at 2.0x fontScale)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ColorKeyChip(color = colors.electricVioletBright, label = "Active Focus")
                        ColorKeyChip(color = colors.coralFlame, label = "⇄ Changing")
                        ColorKeyChip(color = colors.neonMint, label = "✓ Locked / Path")
                        ColorKeyChip(color = colors.structuralSlateMuted, label = "Eliminated")
                    }
                }

                TopicGuideTab.HOW_TO_USE -> {
                    HowToUseSectionCard(
                        badge = "WATCH",
                        title = "Watch Step-by-Step",
                        body = tutorial.watchTip,
                        accent = colors.electricVioletBright
                    )
                    HowToUseSectionCard(
                        badge = "TRY",
                        title = "Try Your Own Input",
                        body = "${tutorial.tryTouchTip}\n\n${tutorial.tryDockTip}",
                        accent = colors.neonMint
                    )
                    HowToUseSectionCard(
                        badge = "DECIDE",
                        title = "You Decide the Next Step",
                        body = tutorial.decideTip,
                        accent = colors.coralFlame
                    )

                    if (hasDismissedModeTips) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.structuralSlate)
                                .border(1.dp, colors.electricVioletBright, RoundedCornerShape(12.dp))
                                .unravelAccessibleClick(
                                    contentDescription = "Show inline mode tips again",
                                    role = Role.Button,
                                    onClick = onRestoreInlineModeTips
                                )
                                .padding(vertical = 12.dp, horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Show Inline Mode Tips Again",
                                style = typography.pillLabelAccessible.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }

                TopicGuideTab.CS_BRIDGE -> {
                    Text(
                        text = "Ready to connect the everyday idea to computer science vocabulary and Kotlin code?",
                        style = typography.storyCardBody.copy(color = colors.textTelemetry)
                    )

                    // Concept-to-CS Bridge Table
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        blueprint.bridgeTerms.forEach { term ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surfaceGlass)
                                    .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "${term.everydayTerm}  →  ${term.csTerm}",
                                        style = typography.storyCardHeadline.copy(
                                            color = colors.neonMint,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Text(
                                        text = term.plainMeaning,
                                        style = typography.storyCardBody.copy(color = colors.textPrimary)
                                    )
                                    if (term.codeSnippetHint.isNotBlank()) {
                                        Text(
                                            text = term.codeSnippetHint,
                                            style = typography.codeXRayBody.copy(color = colors.electricVioletBright)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Big-O Performance Summary demystified
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.structuralSlateMuted)
                            .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "BEST ${blueprint.algorithmId.timeComplexityBest}",
                                    style = typography.captionAccessible.copy(color = colors.neonMint, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "WORST ${blueprint.algorithmId.timeComplexityWorst}",
                                    style = typography.captionAccessible.copy(color = colors.coralFlame, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "SPACE ${blueprint.algorithmId.spaceComplexity}",
                                    style = typography.captionAccessible.copy(color = colors.electricVioletBright, fontWeight = FontWeight.Bold)
                                )
                            }
                            Text(
                                text = blueprint.worstCaseTrigger,
                                style = typography.captionAccessible.copy(color = colors.textTelemetry)
                            )
                        }
                    }

                    // 1-Tap Code Drawer Launcher
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.electricVioletBright)
                            .unravelAccessibleClick(
                                contentDescription = "Open step-by-step code drawer",
                                role = Role.Button,
                                onClick = onOpenCodeDrawer
                            )
                            .padding(vertical = 12.dp, horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Open Step-by-Step Code Drawer",
                            style = typography.pillLabelAccessible.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }

            // Action Footer (>= 48.dp touch targets)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.structuralSlate)
                        .border(1.dp, colors.coralFlame.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .unravelAccessibleClick(
                            contentDescription = "Try a tough stress-test puzzle",
                            role = Role.Button,
                            onClick = onLoadWorstCase
                        )
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isEveryday) "Try Tough Case" else "Try Worst-Case",
                        style = typography.pillLabelAccessible.copy(color = colors.coralFlame, fontWeight = FontWeight.Bold)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.neonMint)
                        .unravelAccessibleClick(
                            contentDescription = "Close guide and return to visual sandbox",
                            role = Role.Button,
                            onClick = onDismiss
                        )
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Start Guided Steps",
                        style = typography.pillLabelAccessible.copy(color = colors.canvasVoid, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun HowToUseSectionCard(
    badge: String,
    title: String,
    body: String,
    accent: Color
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceGlass)
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "$badge · $title",
                style = typography.captionAccessible.copy(color = accent, fontWeight = FontWeight.Bold)
            )
            Text(
                text = body,
                style = typography.storyCardBody.copy(color = colors.textPrimary)
            )
        }
    }
}

@Composable
private fun ColorKeyChip(color: Color, label: String) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
                .border(0.5.dp, colors.surfaceGlassBorder, CircleShape)
        )
        Text(
            text = label,
            style = typography.captionAccessible.copy(color = colors.textTelemetry)
        )
    }
}

@Composable
private fun ProceduralInvariantDiagram(
    category: SandboxCategory,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (category) {
            SandboxCategory.ARRAY_POINTER -> {
                val heights = listOf(0.35f, 0.55f, 0.72f, 0.90f, 0.45f, 0.80f)
                val slotW = w / heights.size
                heights.forEachIndexed { i, frac ->
                    val barW = slotW * 0.6f
                    val left = i * slotW + (slotW - barW) / 2f
                    val barH = h * frac
                    val color = when (i) {
                        1, 2 -> colors.electricVioletBright
                        5 -> colors.neonMint
                        0 -> colors.structuralSlateMuted
                        else -> colors.structuralSlate
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, h - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }
            SandboxCategory.HIERARCHICAL_TREE -> {
                val root = Offset(w * 0.5f, h * 0.24f)
                val left = Offset(w * 0.30f, h * 0.76f)
                val right = Offset(w * 0.70f, h * 0.76f)
                val r = h * 0.19f
                drawLine(colors.electricVioletBright, root, left, strokeWidth = 3f, cap = StrokeCap.Round)
                drawLine(colors.neonMint, root, right, strokeWidth = 3f, cap = StrokeCap.Round)
                drawCircle(colors.electricVioletBright, r, root)
                drawCircle(colors.structuralSlate, r, left)
                drawCircle(colors.neonMint, r, right)
            }
            SandboxCategory.LINKED_STACK_QUEUE -> {
                val r = h * 0.24f
                val cy = h * 0.5f
                val xs = listOf(w * 0.2f, w * 0.5f, w * 0.8f)
                drawLine(colors.electricVioletBright, Offset(xs[0] + r, cy), Offset(xs[1] - r, cy), strokeWidth = 3f)
                drawLine(colors.coralFlame, Offset(xs[1] + r, cy), Offset(xs[2] - r, cy), strokeWidth = 3f)
                drawCircle(colors.neonMint, r, Offset(xs[0], cy))
                drawCircle(colors.electricVioletBright, r, Offset(xs[1], cy))
                drawCircle(colors.structuralSlate, r, Offset(xs[2], cy))
            }
            SandboxCategory.SPATIAL_GRID_GRAPH -> {
                val cols = 5
                val rows = 2
                val cell = minOf(w / (cols + 1), h / rows) * 0.85f
                val startX = (w - cols * cell) / 2f
                val startY = (h - rows * cell) / 2f
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val color = when {
                            r == 0 && c == 0 -> colors.electricVioletBright
                            r == 1 && c == 4 -> colors.coralFlame
                            r == 0 && c in 1..3 -> colors.neonMint
                            r == 1 && c == 2 -> colors.structuralSlateMuted
                            else -> colors.structuralSlate
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(startX + c * cell + 2f, startY + r * cell + 2f),
                            size = Size(cell - 4f, cell - 4f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 1-line dismissible mode orientation strip (WP-74 / WP-95).
 * Always restorable from [TopicGuideSheet] Tab 2 ("Show Inline Mode Tips Again").
 */
@Composable
fun ModePurposeBanner(
    mode: SandboxMode,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    lens: ExperienceLens = ExperienceLens.EVERYDAY
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.electricVioletDeep.copy(alpha = 0.25f))
            .border(1.dp, colors.electricVioletBright.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "${mode.labelForLens(lens)}: ${mode.descriptionForLens(lens)}",
            style = typography.captionAccessible.copy(color = colors.textPrimary),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.size(4.dp))
        Box(
            modifier = Modifier
                .unravelAccessibleClick(
                    contentDescription = "Dismiss inline mode tip",
                    role = Role.Button,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "✕",
                style = typography.pillLabelAccessible.copy(
                    color = colors.textTelemetry,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}
