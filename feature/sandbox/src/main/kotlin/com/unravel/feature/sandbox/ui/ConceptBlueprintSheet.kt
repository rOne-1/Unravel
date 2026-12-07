package com.unravel.feature.sandbox.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.AlgorithmConceptBlueprint
import com.unravel.core.engine.model.SandboxCategory
import com.unravel.feature.sandbox.model.SandboxMode

/**
 * Tier 2 `[?]` Concept Blueprint Modal Bottom Sheet (WP-74 / Blueprint §4).
 * Scannable in 15 seconds: mental model analogy, procedural invariant mini-diagram,
 * contextual 4-color legend, complexity intuition + worst-case trigger, and action footer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConceptBlueprintSheet(
    blueprint: AlgorithmConceptBlueprint,
    onDismiss: () -> Unit,
    onLoadWorstCase: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            // 1. Header & Mental Model Analogy
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "CONCEPT BLUEPRINT · ${blueprint.algorithmId.title.uppercase()}",
                    style = typography.hudMicroLabel.copy(
                        color = colors.electricVioletBright,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                )
                Text(
                    text = blueprint.tagline,
                    style = typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = blueprint.mentalModelAnalogy,
                    style = typography.bodyMedium.copy(
                        color = colors.textTelemetry,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                )
            }

            // 2. Procedural Invariant Mini-Diagram + Rule & Tie-Breaker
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
                        text = "INVARIANT: ${blueprint.coreInvariantRule}",
                        style = typography.bodyMedium.copy(
                            color = colors.neonMint,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    )
                    Text(
                        text = "TIE-BREAKER: ${blueprint.tieBreakerSummary}",
                        style = typography.bodyMedium.copy(
                            color = colors.textTelemetry,
                            fontSize = 11.5.sp
                        )
                    )
                }
            }

            // 3. Contextual 4-Color Visual Key
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ColorKeyChip(color = colors.electricVioletBright, label = "Compare / Focus")
                ColorKeyChip(color = colors.coralFlame, label = "Swap / Mutate")
                ColorKeyChip(color = colors.neonMint, label = "Locked / Path")
                ColorKeyChip(color = colors.structuralSlateMuted, label = "Eliminated")
            }

            // 4. Performance Intuition Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.structuralSlateMuted)
                    .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "BEST ${blueprint.algorithmId.timeComplexityBest}",
                            style = typography.hudMicroLabel.copy(color = colors.neonMint, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "WORST ${blueprint.algorithmId.timeComplexityWorst}",
                            style = typography.hudMicroLabel.copy(color = colors.coralFlame, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "SPACE ${blueprint.algorithmId.spaceComplexity}",
                            style = typography.hudMicroLabel.copy(color = colors.electricVioletBright, fontWeight = FontWeight.Bold)
                        )
                    }
                    Text(
                        text = blueprint.worstCaseTrigger,
                        style = typography.bodyMedium.copy(color = colors.textTelemetry, fontSize = 11.5.sp)
                    )
                }
            }

            // 5. Action Footer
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
                        .clickable { onLoadWorstCase() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Try Worst-Case",
                        style = typography.labelMedium.copy(color = colors.coralFlame, fontWeight = FontWeight.Bold)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.neonMint)
                        .clickable { onDismiss() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Start Guided Steps",
                        style = typography.labelMedium.copy(color = colors.canvasVoid, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorKeyChip(color: Color, label: String) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
                .border(0.5.dp, colors.surfaceGlassBorder, CircleShape)
        )
        Text(
            text = label,
            style = typography.hudMicroLabel.copy(color = colors.textTelemetry, fontSize = 9.sp)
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
 * 1-line dismissible mode orientation strip explaining `LEARN`, `BUILD`, or `PREDICT` (WP-74).
 */
@Composable
fun ModePurposeBanner(
    mode: SandboxMode,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colors.electricVioletDeep.copy(alpha = 0.25f))
            .border(1.dp, colors.electricVioletBright.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "${mode.displayLabel}: ${mode.modeDescription}",
            style = typography.hudMicroLabel.copy(color = colors.textPrimary, fontSize = 10.sp),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = "✕",
            style = typography.hudMicroLabel.copy(color = colors.textTelemetry, fontWeight = FontWeight.Bold),
            modifier = Modifier.clickable { onDismiss() }
        )
    }
}
