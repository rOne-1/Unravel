package com.unravel.feature.sandbox.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelSyntaxHighlighter
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.AlgorithmCodeSpec
import com.unravel.core.engine.model.CodeLanguageMode
import com.unravel.core.engine.model.SemanticTone
import com.unravel.core.engine.model.VariableWatch
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList

/**
 * Pure helper resolving the active 1-based line index and peek line text for [LiveCodeTraceSheet].
 */
object LiveCodeTraceHelper {
    fun resolveActiveLineIndex(
        languageMode: CodeLanguageMode,
        plainLineIndex: Int,
        kotlinLineIndex: Int,
        lineCount: Int
    ): Int {
        if (lineCount <= 0) return 0
        val raw = when (languageMode) {
            CodeLanguageMode.PLAIN_LOGIC -> plainLineIndex
            CodeLanguageMode.KOTLIN -> kotlinLineIndex
        }
        return raw.coerceIn(1, lineCount)
    }

    fun resolvePeekLineText(lines: List<String>, activeLineIndex1Based: Int): String {
        if (lines.isEmpty()) return ""
        val idx = (activeLineIndex1Based - 1).coerceIn(0, lines.lastIndex)
        return lines[idx].trim()
    }
}

/**
 * V2 Live Code Trace Sheet (WP-72 / JC-41 / JC-42):
 * - Uses [UnravelSyntaxHighlighter] with guaranteed opaque `alpha == 1.0f` tokens (fixes DEFECT-BETA-005).
 * - Supports 1-tap `PLAIN | KOTLIN` toggle over [AlgorithmCodeSpec].
 * - Displays an inline 1-line active syntax peek when collapsed (`~38.dp`).
 * - Renders typed [VariableWatch] pills color-coded by [SemanticTone].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveCodeTraceSheet(
    codeSpec: AlgorithmCodeSpec,
    languageMode: CodeLanguageMode,
    plainLineIndex: Int,
    kotlinLineIndex: Int,
    variableWatches: ImmutableList<VariableWatch>,
    onLanguageModeChange: (CodeLanguageMode) -> Unit,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    hazeState: HazeState? = null,
    onHideCode: (() -> Unit)? = null
) {
    var isExpanded by remember { mutableStateOf(initiallyExpanded) }
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val glass = UnravelTheme.glass
    val listState = rememberLazyListState()

    val rawLines = remember(codeSpec, languageMode) {
        codeSpec.linesFor(languageMode)
    }
    val activeLineIndex = LiveCodeTraceHelper.resolveActiveLineIndex(
        languageMode = languageMode,
        plainLineIndex = plainLineIndex,
        kotlinLineIndex = kotlinLineIndex,
        lineCount = rawLines.size
    )

    val isKotlin = languageMode == CodeLanguageMode.KOTLIN
    val lineAnnotatedStrings = remember(rawLines, isKotlin) {
        UnravelSyntaxHighlighter.highlightLines(rawLines, isKotlin = isKotlin)
    }

    val peekAnnotated = remember(lineAnnotatedStrings, activeLineIndex) {
        if (lineAnnotatedStrings.isEmpty()) null
        else lineAnnotatedStrings[(activeLineIndex - 1).coerceIn(0, lineAnnotatedStrings.lastIndex)]
    }

    LaunchedEffect(activeLineIndex, isExpanded) {
        if (isExpanded && activeLineIndex in 1..lineAnnotatedStrings.size) {
            listState.animateScrollToItem((activeLineIndex - 1).coerceAtLeast(0))
        }
    }

    val sheetShape = RoundedCornerShape(14.dp)
    val hazeModifier = if (hazeState != null) {
        Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = glass.toHazeBlurStyle())
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(hazeModifier)
            .clip(sheetShape)
            .background(colors.surfaceGlass)
            .border(1.dp, colors.surfaceGlassBorder, sheetShape)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header + 1-Line Collapsed Peek + PLAIN | KOTLIN Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .unravelAccessibleClick(
                        contentDescription = if (isExpanded) "Collapse live code trace" else "Expand live code trace",
                        role = Role.Button,
                        stateDescription = if (isExpanded) "Expanded" else "Collapsed",
                        onClick = { isExpanded = !isExpanded }
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.electricVioletBright)
                )

                Text(
                    text = if (isExpanded) "LIVE CODE TRACE" else "L$activeLineIndex:",
                    style = typography.hudMicroLabel.copy(
                        color = if (isExpanded) colors.textPrimary else colors.electricVioletBright,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                )

                // Collapsed 1-Line Active Syntax Peek
                if (!isExpanded && peekAnnotated != null) {
                    Text(
                        text = peekAnnotated,
                        style = typography.codeXRayBody.copy(color = colors.textPrimary, fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                // 1-Tap PLAIN | KOTLIN Segmented Toggle
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.structuralSlateMuted)
                        .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(8.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    LanguageTogglePill(
                        label = "PLAIN",
                        selected = languageMode == CodeLanguageMode.PLAIN_LOGIC,
                        onClick = { onLanguageModeChange(CodeLanguageMode.PLAIN_LOGIC) }
                    )
                    LanguageTogglePill(
                        label = "KT",
                        selected = languageMode == CodeLanguageMode.KOTLIN,
                        onClick = { onLanguageModeChange(CodeLanguageMode.KOTLIN) }
                    )
                }

                if (onHideCode != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.structuralSlateMuted)
                            .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(8.dp))
                            .unravelAccessibleClick(
                                contentDescription = "Hide code drawer and return to visual focus",
                                role = Role.Button,
                                onClick = onHideCode
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Hide",
                            style = typography.pillLabelAccessible.copy(color = colors.textTelemetry)
                        )
                    }
                }

                val chevronRotation by animateFloatAsState(
                    targetValue = if (isExpanded) 180f else 0f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
                    label = "traceChevronRotation"
                )
                Text(
                    text = "▲",
                    color = colors.textTelemetry,
                    fontSize = 12.sp,
                    modifier = Modifier.rotate(chevronRotation)
                )
            }

            // Expandable Synchronized Code Body
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 190.dp)
                        .padding(bottom = 6.dp)
                ) {
                    itemsIndexed(lineAnnotatedStrings) { index, annotatedLine ->
                        val lineNumber = index + 1
                        val isLineActive = lineNumber == activeLineIndex

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isLineActive) colors.electricVioletBright.copy(alpha = 0.16f)
                                    else Color.Transparent
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(18.dp)
                                        .background(
                                            if (isLineActive) colors.electricVioletBright else Color.Transparent,
                                            RoundedCornerShape(2.dp)
                                        )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = lineNumber.toString().padStart(2, ' '),
                                    style = typography.codeXRayBody.copy(
                                        color = if (isLineActive) colors.electricVioletBright else colors.textTelemetry,
                                        fontWeight = if (isLineActive) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 12.sp
                                    ),
                                    modifier = Modifier.width(22.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = annotatedLine,
                                    style = typography.codeXRayBody.copy(
                                        color = colors.textPrimary,
                                        fontSize = 12.sp
                                    )
                                )
                            }

                            // Typed VariableWatch pills beneath active line
                            if (isLineActive && variableWatches.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 34.dp, end = 12.dp, top = 3.dp, bottom = 5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    variableWatches.forEach { watch ->
                                        val valueColor = when (watch.tone) {
                                            SemanticTone.RESOLVED_MINT -> colors.neonMint
                                            SemanticTone.MUTATION_CORAL -> colors.coralFlame
                                            SemanticTone.FOCUS_VIOLET -> colors.electricVioletBright
                                            SemanticTone.NEUTRAL -> colors.textPrimary
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colors.structuralSlate)
                                                .border(1.dp, valueColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = watch.name,
                                                    style = typography.captionAccessible.copy(
                                                        color = colors.textTelemetry,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                )
                                                Text(
                                                    text = "=",
                                                    style = typography.captionAccessible.copy(color = colors.textTelemetry)
                                                )
                                                Text(
                                                    text = watch.displayValue,
                                                    style = typography.captionAccessible.copy(
                                                        color = valueColor,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) colors.electricVioletBright else Color.Transparent)
            .unravelAccessibleClick(
                contentDescription = if (label == "PLAIN") "Step recipe plain logic mode" else "Kotlin code mode",
                role = Role.Tab,
                stateDescription = if (selected) "Selected" else "Not selected",
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typography.pillLabelAccessible.copy(
                color = if (selected) colors.textPrimary else colors.textTelemetry,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}

/**
 * Backward-compatible alias delegating to [LiveCodeTraceSheet].
 */
@Composable
fun SynchronizedCodeXRaySheet(
    codeSnippet: String,
    activeLineIndex: Int,
    variableBindings: ImmutableMap<String, String>,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = true,
    hazeState: HazeState? = null
) {
    val lines = remember(codeSnippet) { codeSnippet.lines().toImmutableList() }
    val watches = remember(variableBindings) {
        variableBindings.map { (k, v) -> VariableWatch(k, v, SemanticTone.FOCUS_VIOLET) }.toImmutableList()
    }
    LiveCodeTraceSheet(
        codeSpec = AlgorithmCodeSpec(plainLogicLines = lines, kotlinCodeLines = lines),
        languageMode = CodeLanguageMode.KOTLIN,
        plainLineIndex = activeLineIndex,
        kotlinLineIndex = activeLineIndex,
        variableWatches = watches,
        onLanguageModeChange = {},
        modifier = modifier,
        initiallyExpanded = initiallyExpanded,
        hazeState = hazeState
    )
}
