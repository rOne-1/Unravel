package com.unravel.feature.sandbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.RotationDirection
import com.unravel.core.engine.model.VisualStructureState
import com.unravel.feature.sandbox.model.SandboxIntent
import com.unravel.feature.sandbox.model.SandboxUiState
import com.unravel.feature.sandbox.model.TopicGuideTab
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur

data class PredictChoice(
    val label: String,
    val action: ExpectedAction,
    val isExpectedCorrect: Boolean
)

/**
 * Pure semantic choice pill builder for Zone 6 [PredictDecisionDock] (WP-76 / WP-84 / JC-52 / JC-53).
 */
object PredictChoiceBuilder {
    fun buildChoices(frame: AlgorithmFrame): List<PredictChoice> =
        buildChoices(AlgorithmId.BUBBLE_SORT, frame)

    fun buildChoices(algorithmId: AlgorithmId, frame: AlgorithmFrame): List<PredictChoice> {
        val expected = frame.expectedUserAction ?: return emptyList()
        val flipOrder = (frame.stepIndex + algorithmId.ordinal) % 2 == 1

        fun orderedPair(primary: PredictChoice, secondary: PredictChoice): List<PredictChoice> =
            if (flipOrder) listOf(secondary, primary) else listOf(primary, secondary)

        return when (expected) {
            is ExpectedAction.SwapIndices -> {
                val arr = (frame.structureState as? VisualStructureState.ArrayState)?.items
                val vA = arr?.getOrNull(expected.indexA)?.value
                val vB = arr?.getOrNull(expected.indexB)?.value
                val swapLabel = if (vA != null && vB != null) "⇄ Swap $vA & $vB" else "⇄ Swap [${expected.indexA}, ${expected.indexB}]"
                // Canonical spatial layout: Swap always left, Keep Order always right
                listOf(
                    PredictChoice(swapLabel, expected, isExpectedCorrect = true),
                    PredictChoice("→ Keep Order", ExpectedAction.KeepAndAdvance, isExpectedCorrect = false)
                )
            }
            ExpectedAction.KeepAndAdvance -> {
                when (algorithmId) {
                    AlgorithmId.BINARY_SEARCH, AlgorithmId.TWO_POINTERS -> {
                        val matchChoice = PredictChoice("✓ Target Matched", ExpectedAction.KeepAndAdvance, isExpectedCorrect = true)
                        val keepChoice = PredictChoice("→ Keep Searching", ExpectedAction.MovePointer("mid", 0), isExpectedCorrect = false)
                        orderedPair(matchChoice, keepChoice)
                    }
                    AlgorithmId.MERGE_SORT -> {
                        val takeLeft = PredictChoice("↙ Take Left Front", ExpectedAction.KeepAndAdvance, isExpectedCorrect = true)
                        val takeRight = PredictChoice("↘ Take Right Front", ExpectedAction.SwapIndices(0, 1), isExpectedCorrect = false)
                        listOf(takeLeft, takeRight)
                    }
                    else -> {
                        val active = (frame.structureState as? VisualStructureState.ArrayState)?.activeIndices?.sorted()
                        val distractor = if (active != null && active.size >= 2) {
                            ExpectedAction.SwapIndices(active[0], active[1])
                        } else {
                            ExpectedAction.SwapIndices(0, 1)
                        }
                        // Canonical spatial layout: Swap always left, Keep Order always right
                        listOf(
                            PredictChoice("⇄ Swap", distractor, isExpectedCorrect = false),
                            PredictChoice("→ Keep Order", ExpectedAction.KeepAndAdvance, isExpectedCorrect = true)
                        )
                    }
                }
            }
            is ExpectedAction.MovePointer -> {
                val altIdx = if (expected.targetIndex > 0) expected.targetIndex - 1 else expected.targetIndex + 1
                val correct = PredictChoice("Move ${expected.pointerName} → ${expected.targetIndex}", expected, isExpectedCorrect = true)
                val wrong = PredictChoice("Move ${expected.pointerName} → $altIdx", ExpectedAction.MovePointer(expected.pointerName, altIdx), isExpectedCorrect = false)
                orderedPair(correct, wrong)
            }
            is ExpectedAction.SelectBranch -> {
                if (expected.targetNodeId.endsWith(":LEFT") || expected.targetNodeId.endsWith(":RIGHT")) {
                    val parentId = expected.targetNodeId.substringBeforeLast(":")
                    val isLeftCorrect = expected.targetNodeId.endsWith(":LEFT")
                    listOf(
                        PredictChoice("↙ Attach Left", ExpectedAction.SelectBranch("$parentId:LEFT"), isExpectedCorrect = isLeftCorrect),
                        PredictChoice("↘ Attach Right", ExpectedAction.SelectBranch("$parentId:RIGHT"), isExpectedCorrect = !isLeftCorrect)
                    )
                } else {
                    val tree = frame.structureState as? VisualStructureState.HierarchyTreeState
                    val activeNode = tree?.nodes?.firstOrNull { it.id.toString() == tree.activeNodeId }
                    val leftId = activeNode?.leftId?.toString()
                    val rightId = activeNode?.rightId?.toString()
                    val isLeftCorrect = leftId == expected.targetNodeId
                    val isRightCorrect = rightId == expected.targetNodeId
                    when {
                        leftId != null && rightId != null -> listOf(
                            PredictChoice("↙ Branch Left", ExpectedAction.SelectBranch(leftId), isExpectedCorrect = isLeftCorrect),
                            PredictChoice("↘ Branch Right", ExpectedAction.SelectBranch(rightId), isExpectedCorrect = isRightCorrect)
                        )
                        else -> listOf(
                            PredictChoice("↙ Branch Left", if (isLeftCorrect) expected else ExpectedAction.SelectBranch("wrong-left"), isExpectedCorrect = isLeftCorrect),
                            PredictChoice("↘ Branch Right", if (!isLeftCorrect) expected else ExpectedAction.SelectBranch("wrong-right"), isExpectedCorrect = !isLeftCorrect)
                        )
                    }
                }
            }
            is ExpectedAction.RotateSubtree -> {
                listOf(
                    PredictChoice("↻ Rotate Right", ExpectedAction.RotateSubtree(expected.pivotNodeId, RotationDirection.RIGHT), isExpectedCorrect = expected.direction == RotationDirection.RIGHT),
                    PredictChoice("↺ Rotate Left", ExpectedAction.RotateSubtree(expected.pivotNodeId, RotationDirection.LEFT), isExpectedCorrect = expected.direction == RotationDirection.LEFT)
                )
            }
            is ExpectedAction.RewirePointer -> {
                val correct = PredictChoice("Rewire Link", expected, isExpectedCorrect = true)
                val wrong = PredictChoice("Keep Existing Link", ExpectedAction.KeepAndAdvance, isExpectedCorrect = false)
                orderedPair(correct, wrong)
            }
            is ExpectedAction.ExpandFrontierNode -> {
                val graph = frame.structureState as? VisualStructureState.SpatialGridGraphState
                val vertexMap = graph?.vertices?.associateBy { it.id.toString() }.orEmpty()
                fun labelOf(id: String): String {
                    val v = vertexMap[id]
                    return v?.label?.ifBlank { "(${v.gridRow},${v.gridCol})" } ?: "Next Cell"
                }
                val expectedLabel = labelOf(expected.vertexId)
                val competingFrontierId = graph?.frontierIds?.firstOrNull { it != expected.vertexId }
                val correct = PredictChoice("Expand $expectedLabel", expected, isExpectedCorrect = true)
                val wrong = if (competingFrontierId != null) {
                    PredictChoice(
                        "Expand ${labelOf(competingFrontierId)}",
                        ExpectedAction.ExpandFrontierNode(competingFrontierId),
                        isExpectedCorrect = false
                    )
                } else {
                    PredictChoice("Skip Frontier", ExpectedAction.KeepAndAdvance, isExpectedCorrect = false)
                }
                orderedPair(correct, wrong)
            }
        }
    }
}

/**
 * Zone 6 PREDICT Mode Decision Dock (WP-76 / JC-46).
 * Provides explicit semantic choice pills alongside direct canvas gestures,
 * plus `[Show Hint]` after 2 consecutive misses on the same checkpoint.
 */
@Composable
fun PredictDecisionDock(
    state: SandboxUiState,
    onIntent: (SandboxIntent) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val glass = UnravelTheme.glass
    val frame = state.currentFrame

    val choices = remember(state.algorithmId, frame) {
        if (frame != null) PredictChoiceBuilder.buildChoices(state.algorithmId, frame) else emptyList()
    }

    val dockShape = RoundedCornerShape(16.dp)
    val hazeModifier = if (hazeState != null) {
        Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = glass.toHazeBlurStyle())
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(hazeModifier)
            .clip(dockShape)
            .background(colors.surfaceGlass)
            .border(1.dp, colors.electricVioletBright.copy(alpha = 0.5f), dockShape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (choices.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    choices.forEach { choice ->
                        val isHintHighlighted = state.isHintRevealed && choice.isExpectedCorrect
                        val pillShape = RoundedCornerShape(10.dp)
                        val bg = if (isHintHighlighted) colors.neonMint.copy(alpha = 0.22f) else colors.structuralSlate
                        val border = if (isHintHighlighted) colors.neonMint else colors.electricVioletBright.copy(alpha = 0.65f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(pillShape)
                                .background(bg)
                                .border(1.5.dp, border, pillShape)
                                .unravelAccessibleClick(
                                    contentDescription = "Choose ${choice.label}",
                                    role = Role.Button,
                                    onClick = { onIntent(SandboxIntent.SubmitChallengeAction(choice.action)) }
                                )
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = choice.label,
                                style = typography.pillLabelAccessible.copy(
                                    color = if (isHintHighlighted) colors.neonMint else colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 2
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.electricVioletDeep.copy(alpha = 0.35f))
                            .border(1.dp, colors.electricVioletBright, RoundedCornerShape(8.dp))
                            .unravelAccessibleClick(
                                contentDescription = "How Decide mode works",
                                role = Role.Button,
                                onClick = { onIntent(SandboxIntent.OpenTopicGuide(TopicGuideTab.HOW_TO_USE)) }
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "? How this mode works",
                            style = typography.pillLabelAccessible.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }

                    if (state.consecutiveMissesOnFrame >= 2 && !state.isHintRevealed) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.electricVioletDeep.copy(alpha = 0.4f))
                                .border(1.dp, colors.electricVioletBright, RoundedCornerShape(8.dp))
                                .unravelAccessibleClick(
                                    contentDescription = "Show hint for this decision step",
                                    role = Role.Button,
                                    onClick = { onIntent(SandboxIntent.RevealPredictHint) }
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Show Hint",
                                style = typography.pillLabelAccessible.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.currentFrameIndex >= state.totalFrames - 1) {
                            "Checkpoint run complete (${state.decisionSyncPercent}% sync)"
                        } else {
                            "Advancing to next decision checkpoint..."
                        },
                        style = typography.captionAccessible.copy(color = colors.textTelemetry),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.electricVioletBright)
                            .unravelAccessibleClick(
                                contentDescription = if (state.currentFrameIndex >= state.totalFrames - 1) {
                                    "Restart checkpoint run"
                                } else {
                                    "Advance to next decision checkpoint"
                                },
                                role = Role.Button,
                                onClick = {
                                    if (state.currentFrameIndex >= state.totalFrames - 1) {
                                        onIntent(SandboxIntent.ResetDataset())
                                    } else {
                                        onIntent(SandboxIntent.StepForward)
                                    }
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.currentFrameIndex >= state.totalFrames - 1) "Restart" else "Next ▶",
                            style = typography.pillLabelAccessible.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
}
