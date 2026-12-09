package com.unravel.feature.sandbox

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unravel.core.canvasrenderer.accessibility.CanvasAccessibilityAction
import com.unravel.core.canvasrenderer.array.ArrayPointerCanvas
import com.unravel.core.canvasrenderer.graph.SpatialGridGraphCanvas
import com.unravel.core.canvasrenderer.linked.LinkedNodeCanvas
import com.unravel.core.canvasrenderer.tree.HierarchyTreeCanvas
import com.unravel.core.designsystem.accessibility.AccessibilityQuickSettingsSheet
import com.unravel.core.designsystem.accessibility.LocalCalmMotion
import com.unravel.core.designsystem.accessibility.LocalColorBlindSymbols
import com.unravel.core.designsystem.accessibility.LocalHapticsEnabled
import com.unravel.core.designsystem.accessibility.unravelAccessibleClick
import com.unravel.core.designsystem.theme.UnravelTheme
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.StepNarrative
import com.unravel.core.engine.model.VisualStructureState
import com.unravel.feature.sandbox.model.SandboxIntent
import com.unravel.feature.sandbox.model.SandboxMode
import com.unravel.feature.sandbox.model.SandboxUiState
import com.unravel.feature.sandbox.model.TopicGuideTab
import com.unravel.feature.sandbox.ui.BuildModeWorkbenchDock
import com.unravel.feature.sandbox.ui.LiveCodeTraceSheet
import com.unravel.feature.sandbox.ui.MissionAndVariantStrip
import com.unravel.feature.sandbox.ui.ModePurposeBanner
import com.unravel.feature.sandbox.ui.PredictChoiceBuilder
import com.unravel.feature.sandbox.ui.PredictDecisionDock
import com.unravel.feature.sandbox.ui.StepReasoningCard
import com.unravel.feature.sandbox.ui.TimelineScrubberDock
import com.unravel.feature.sandbox.ui.TopicGuideSheet
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/**
 * Top-level Sandbox Screen hosting the 6-Zone Non-Occluding Vertical Flex (Portrait)
 * and Adaptive 2-Pane (Landscape/Expanded >= 600dp) learning workbench (WP-71 / JC-40).
 */
@Composable
fun SandboxScreen(
    viewModel: SandboxViewModel,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Lifecycle observer persisting checkpoint to SessionRepository on ON_PAUSE
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.onLifecyclePause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    SandboxContent(
        state = state,
        onIntent = viewModel::processIntent,
        modifier = modifier,
        onNavigateBack = onNavigateBack
    )
}

/**
 * Stateless content composable rendering the complete 6-Zone Sandbox experience.
 */
@Composable
fun SandboxContent(
    state: SandboxUiState,
    onIntent: (SandboxIntent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null
) {
    val colors = UnravelTheme.colors
    val hazeState = remember { HazeState() }
    val hapticFeedback = LocalHapticFeedback.current

    // Tactile error pulse on invalid PREDICT gesture (honors hapticsEnabled preference)
    LaunchedEffect(state.rejectionPulse, state.hapticsEnabled) {
        if (state.rejectionPulse && state.hapticsEnabled) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val borderPulseColor by animateColorAsState(
        targetValue = if (state.rejectionPulse) colors.coralFlame else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "rejectionBorderPulse"
    )

    val bloomColor = when (state.sandboxMode) {
        SandboxMode.PLAYBACK -> colors.electricVioletDeep.copy(alpha = 0.22f)
        SandboxMode.DIRECT_EDIT -> colors.neonMint.copy(alpha = 0.14f)
        SandboxMode.CHALLENGE_BE_THE_ALGO -> colors.coralFlame.copy(alpha = 0.16f)
    }

    CompositionLocalProvider(
        LocalCalmMotion provides state.calmMotionEnabled,
        LocalColorBlindSymbols provides state.colorBlindSymbolsEnabled,
        LocalHapticsEnabled provides state.hapticsEnabled
    ) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvasVoid)
            .border(2.dp, borderPulseColor)
    ) {
        // Dedicated ambient Haze backdrop (0px overlap over Zone 3 data geometry)
        AmbientGlassBackdrop(
            bloomColor = bloomColor,
            dotColor = colors.surfaceGlassBorder.copy(alpha = 0.28f),
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val isExpandedLayout = maxWidth >= 600.dp

            if (isExpandedLayout) {
                // Adaptive 2-Pane Landscape / Tablet Split (58% Canvas / 42% Cognitive Controls)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SandboxZone1TopBar(
                            state = state,
                            onIntent = onIntent,
                            onNavigateBack = onNavigateBack
                        )
                        MissionAndVariantStrip(
                            state = state,
                            onSelectVariant = { variantId ->
                                onIntent(SandboxIntent.SelectVariant(variantId))
                            }
                        )
                        SandboxZone3CanvasViewport(
                            state = state,
                            onIntent = onIntent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.sandboxMode !in state.dismissedModeBanners) {
                            ModePurposeBanner(
                                mode = state.sandboxMode,
                                lens = state.experienceLens,
                                onDismiss = { onIntent(SandboxIntent.DismissModeBanner(state.sandboxMode)) }
                            )
                        }
                        SandboxControlZones(
                            state = state,
                            onIntent = onIntent,
                            hazeState = hazeState,
                            codeInitiallyExpanded = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                // Portrait 6-Zone Non-Occluding Vertical Flex Stack
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Zone 1: Top Bar (Back, Title + [?], LEARN | BUILD | PREDICT)
                    SandboxZone1TopBar(
                        state = state,
                        onIntent = onIntent,
                        onNavigateBack = onNavigateBack,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    // Zone 2: Mission Goal, Sub-Variant Switcher & Call-Stack Breadcrumb
                    MissionAndVariantStrip(
                        state = state,
                        onSelectVariant = { variantId ->
                            onIntent(SandboxIntent.SelectVariant(variantId))
                        }
                    )

                    // Zone 3: Safe Interactive Canvas Viewport (0px HUD occlusion)
                    SandboxZone3CanvasViewport(
                        state = state,
                        onIntent = onIntent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    // Optional 1-line mode orientation strip
                    if (state.sandboxMode !in state.dismissedModeBanners) {
                        ModePurposeBanner(
                            mode = state.sandboxMode,
                            lens = state.experienceLens,
                            onDismiss = { onIntent(SandboxIntent.DismissModeBanner(state.sandboxMode)) },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }

                    // Zones 4, 5, 6: Step Reasoning Card, Live Code Trace, Mode Dock
                    SandboxControlZones(
                        state = state,
                        onIntent = onIntent,
                        hazeState = hazeState,
                        codeInitiallyExpanded = false,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }

        // WP-95: Always-Available 3-Tab [? Guide] Hub (openable unlimited times)
        if (state.isConceptSheetVisible) {
            TopicGuideSheet(
                blueprint = state.conceptBlueprint,
                activeTab = state.activeGuideTab,
                experienceLens = state.experienceLens,
                hasDismissedModeTips = state.dismissedModeBanners.isNotEmpty(),
                onSelectTab = { tab -> onIntent(SandboxIntent.SelectTopicGuideTab(tab)) },
                onDismiss = { onIntent(SandboxIntent.DismissConceptSheet) },
                onLoadWorstCase = { onIntent(SandboxIntent.LoadWorstCaseInBuild) },
                onRestoreInlineModeTips = { onIntent(SandboxIntent.RestoreInlineModeTips) },
                onOpenCodeDrawer = { onIntent(SandboxIntent.OpenCodeBridgeFromGuide) }
            )
        }

        // WP-97: Shared [Aa] Display, Language & Accessibility Quick-Settings Sheet
        if (state.isAccessibilitySheetVisible) {
            AccessibilityQuickSettingsSheet(
                isEverydayLens = state.experienceLens == ExperienceLens.EVERYDAY,
                calmMotionEnabled = state.calmMotionEnabled,
                colorBlindSymbolsEnabled = state.colorBlindSymbolsEnabled,
                hapticsEnabled = state.hapticsEnabled,
                onSelectEverydayLens = { everyday ->
                    onIntent(
                        SandboxIntent.SetExperienceLens(
                            if (everyday) ExperienceLens.EVERYDAY else ExperienceLens.TECHNICAL_CODE
                        )
                    )
                },
                onToggleCalmMotion = { enabled ->
                    onIntent(SandboxIntent.SetCalmMotionEnabled(enabled))
                },
                onToggleColorBlindSymbols = { enabled ->
                    onIntent(SandboxIntent.SetColorBlindSymbolsEnabled(enabled))
                },
                onToggleHaptics = { enabled ->
                    onIntent(SandboxIntent.SetHapticsEnabled(enabled))
                },
                onDismiss = { onIntent(SandboxIntent.ToggleAccessibilitySheet(false)) }
            )
        }
    }
    }
}

/**
 * Allocation-free ambient backdrop (`Guardrail 3`) feeding `hazeSource` behind glass docks.
 */
@Composable
private fun AmbientGlassBackdrop(
    bloomColor: Color,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val bloomBrush = remember(bloomColor) {
        Brush.radialGradient(
            colors = listOf(bloomColor, Color.Transparent)
        )
    }
    Canvas(modifier = modifier) {
        drawRect(brush = bloomBrush)
        val stepPx = 28.dp.toPx()
        var y = stepPx
        while (y < size.height) {
            var x = stepPx
            while (x < size.width) {
                drawCircle(color = dotColor, radius = 1.1f, center = Offset(x, y))
                x += stepPx
            }
            y += stepPx
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SandboxZone1TopBar(
    state: SandboxUiState,
    onIntent: (SandboxIntent) -> Unit,
    onNavigateBack: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (onNavigateBack != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .unravelAccessibleClick(
                            contentDescription = "Navigate back to Learning Path",
                            role = Role.Button,
                            onClick = onNavigateBack
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceGlass)
                            .border(1.dp, colors.surfaceGlassBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "←", color = colors.textPrimary, fontSize = 16.sp)
                    }
                }
            }

            Text(
                text = state.algorithmId.title,
                style = typography.titleMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // WP-95: Always-Available Labeled [? Guide] Pill (>= 48.dp x 48.dp touch target)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.electricVioletDeep.copy(alpha = 0.35f))
                    .border(1.dp, colors.electricVioletBright, RoundedCornerShape(12.dp))
                    .unravelAccessibleClick(
                        contentDescription = "Open topic and controls guide",
                        role = Role.Button,
                        onClick = { onIntent(SandboxIntent.OpenTopicGuide(TopicGuideTab.THE_IDEA)) }
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "? Guide",
                    style = typography.pillLabelAccessible.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            // WP-97: Shared [Aa] Display, Language & Accessibility Quick-Settings Button (>= 48.dp)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceGlass)
                    .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
                    .unravelAccessibleClick(
                        contentDescription = "Display, language, and accessibility settings",
                        role = Role.Button,
                        onClick = { onIntent(SandboxIntent.ToggleAccessibilitySheet(true)) }
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Aa",
                    style = typography.pillLabelAccessible.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        // Mode Selector Segmented Pill (Watch | Try | Decide in EVERYDAY; LEARN | BUILD | PREDICT in TECHNICAL)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceGlass)
                .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(14.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            ModePill(
                label = SandboxMode.PLAYBACK.labelForLens(state.experienceLens),
                contentDescription = "${SandboxMode.PLAYBACK.everydaySubtitle} mode",
                isSelected = state.sandboxMode == SandboxMode.PLAYBACK,
                onClick = { onIntent(SandboxIntent.SetMode(SandboxMode.PLAYBACK)) }
            )
            ModePill(
                label = SandboxMode.DIRECT_EDIT.labelForLens(state.experienceLens),
                contentDescription = "${SandboxMode.DIRECT_EDIT.everydaySubtitle} mode",
                isSelected = state.sandboxMode == SandboxMode.DIRECT_EDIT,
                onClick = { onIntent(SandboxIntent.SetMode(SandboxMode.DIRECT_EDIT)) }
            )
            ModePill(
                label = SandboxMode.CHALLENGE_BE_THE_ALGO.labelForLens(state.experienceLens),
                contentDescription = "${SandboxMode.CHALLENGE_BE_THE_ALGO.everydaySubtitle} mode",
                isSelected = state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO,
                onClick = { onIntent(SandboxIntent.SetMode(SandboxMode.CHALLENGE_BE_THE_ALGO)) }
            )
        }
    }
}

internal fun shouldSuppressPredictCallouts(state: SandboxUiState): Boolean =
    state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO &&
        state.currentFrame?.expectedUserAction != null &&
        !state.isHintRevealed

internal fun shouldShowCodeTraceSheet(state: SandboxUiState): Boolean =
    state.experienceLens == ExperienceLens.TECHNICAL_CODE || state.isCodeBridgeRevealed

/**
 * WP-97 / JC-62: Builds TalkBack & Switch-Access [CanvasAccessibilityAction]s for the active
 * Sandbox mode & structure so 100% of Try and Decide interactions work without touch coordinates.
 */
internal fun buildSandboxCanvasCustomActions(
    state: SandboxUiState,
    onIntent: (SandboxIntent) -> Unit
): ImmutableList<CanvasAccessibilityAction> {
    val frame = state.currentFrame ?: return persistentListOf()
    return when (state.sandboxMode) {
        SandboxMode.CHALLENGE_BE_THE_ALGO -> {
            PredictChoiceBuilder.buildChoices(state.algorithmId, frame).map { choice ->
                CanvasAccessibilityAction(label = "Decide: ${choice.label}") {
                    onIntent(SandboxIntent.SubmitChallengeAction(choice.action))
                }
            }.toImmutableList()
        }
        SandboxMode.DIRECT_EDIT -> {
            when (val structure = frame.structureState) {
                is VisualStructureState.ArrayState -> buildList {
                    if (structure.items.size >= 2) {
                        add(CanvasAccessibilityAction("Swap first two items") {
                            onIntent(SandboxIntent.DirectEditSwap(0, 1))
                        })
                    }
                    add(CanvasAccessibilityAction("Add an item to the row") {
                        onIntent(SandboxIntent.DirectEditAddArrayElement)
                    })
                    add(CanvasAccessibilityAction("Remove an item from the row") {
                        onIntent(SandboxIntent.DirectEditRemoveArrayElement)
                    })
                }.toImmutableList()
                is VisualStructureState.LinkedNodeState -> buildList {
                    add(CanvasAccessibilityAction("Add item to chain") {
                        onIntent(SandboxIntent.DirectEditPushLinkedNode(42))
                    })
                    add(CanvasAccessibilityAction("Remove item from chain") {
                        onIntent(SandboxIntent.DirectEditPopLinkedNode)
                    })
                }.toImmutableList()
                is VisualStructureState.HierarchyTreeState -> buildList {
                    add(CanvasAccessibilityAction("Add number 45 to tree") {
                        onIntent(SandboxIntent.DirectEditInsertTreeNode(45))
                    })
                    structure.nodes.lastOrNull()?.let { last ->
                        add(CanvasAccessibilityAction("Remove number ${last.value} from tree") {
                            onIntent(SandboxIntent.DirectEditDeleteTreeNode(last.id.toString()))
                        })
                    }
                }.toImmutableList()
                is VisualStructureState.SpatialGridGraphState -> buildList {
                    add(CanvasAccessibilityAction("Toggle obstacle at center square") {
                        onIntent(SandboxIntent.DirectEditGridCell(1, 1))
                    })
                }.toImmutableList()
            }
        }
        SandboxMode.PLAYBACK -> persistentListOf()
    }
}

internal fun resolveGridCellPredictVertexId(
    state: VisualStructureState.SpatialGridGraphState,
    row: Int,
    col: Int
): String {
    val vertex = state.vertices.firstOrNull {
        it.gridRow == row && it.gridCol == col && !it.isObstacle
    }
    return vertex?.id?.toString() ?: "$row,$col"
}

@Composable
private fun SandboxZone3CanvasViewport(
    state: SandboxUiState,
    onIntent: (SandboxIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    val currentFrame = state.currentFrame
    val callouts = if (shouldSuppressPredictCallouts(state)) {
        persistentListOf()
    } else {
        currentFrame?.narrative?.canvasCallouts ?: persistentListOf()
    }
    val safePadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    val canvasActions = remember(state.sandboxMode, state.algorithmId, currentFrame) {
        buildSandboxCanvasCustomActions(state, onIntent)
    }

    Box(modifier = modifier) {
        when (val structure = currentFrame?.structureState) {
            is VisualStructureState.ArrayState -> {
                ArrayPointerCanvas(
                    arrayState = structure,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = safePadding,
                    customActions = canvasActions,
                    accessibilityLens = state.experienceLens,
                    onValueChange = { index, newValue ->
                        if (state.sandboxMode == SandboxMode.DIRECT_EDIT) {
                            onIntent(SandboxIntent.DirectEditArrayValue(index, newValue))
                        }
                    },
                    onBarTap = { index ->
                        if (state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO) {
                            val expected = currentFrame.expectedUserAction
                            when (expected) {
                                is ExpectedAction.MovePointer -> onIntent(
                                    SandboxIntent.SubmitChallengeAction(
                                        ExpectedAction.MovePointer(expected.pointerName, index)
                                    )
                                )
                                is ExpectedAction.KeepAndAdvance -> onIntent(
                                    SandboxIntent.SubmitChallengeAction(ExpectedAction.KeepAndAdvance)
                                )
                                else -> Unit
                            }
                        }
                    },
                    onSwap = { a, b ->
                        if (state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO) {
                            onIntent(SandboxIntent.SubmitChallengeAction(ExpectedAction.SwapIndices(a, b)))
                        } else if (state.sandboxMode == SandboxMode.DIRECT_EDIT) {
                            onIntent(SandboxIntent.DirectEditSwap(a, b))
                        }
                    },
                    onPointerDrag = { pointerName, targetIndex ->
                        if (state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO) {
                            onIntent(
                                SandboxIntent.SubmitChallengeAction(
                                    ExpectedAction.MovePointer(pointerName, targetIndex)
                                )
                            )
                        }
                    },
                    callouts = callouts
                )
            }
            is VisualStructureState.LinkedNodeState -> {
                LinkedNodeCanvas(
                    state = structure,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = safePadding,
                    customActions = canvasActions,
                    accessibilityLens = state.experienceLens,
                    onNodeTap = { nodeId ->
                        when (state.sandboxMode) {
                            SandboxMode.DIRECT_EDIT -> {
                                if (state.algorithmId == AlgorithmId.FLOYD_CYCLE) {
                                    onIntent(SandboxIntent.DirectEditSetCycleEntry(nodeId))
                                }
                            }
                            SandboxMode.CHALLENGE_BE_THE_ALGO -> {
                                val expected = currentFrame.expectedUserAction
                                when (expected) {
                                    is ExpectedAction.MovePointer -> {
                                        val nodeIdx = structure.nodes.indexOfFirst { it.id.toString() == nodeId }
                                        onIntent(
                                            SandboxIntent.SubmitChallengeAction(
                                                ExpectedAction.MovePointer(expected.pointerName, nodeIdx)
                                            )
                                        )
                                    }
                                    is ExpectedAction.RewirePointer -> onIntent(
                                        SandboxIntent.SubmitChallengeAction(
                                            ExpectedAction.RewirePointer(expected.fromNodeId, nodeId)
                                        )
                                    )
                                    else -> onIntent(
                                        SandboxIntent.SubmitChallengeAction(ExpectedAction.SelectBranch(nodeId))
                                    )
                                }
                            }
                            SandboxMode.PLAYBACK -> Unit
                        }
                    },
                    callouts = callouts
                )
            }
            is VisualStructureState.HierarchyTreeState -> {
                val showGhosts = state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO &&
                    currentFrame.expectedUserAction is ExpectedAction.SelectBranch
                HierarchyTreeCanvas(
                    state = structure,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = safePadding,
                    showGhostInsertionSlots = showGhosts,
                    customActions = canvasActions,
                    accessibilityLens = state.experienceLens,
                    onNodeTap = { nodeId ->
                        when (state.sandboxMode) {
                            SandboxMode.DIRECT_EDIT -> {
                                onIntent(SandboxIntent.DirectEditDeleteTreeNode(nodeId))
                            }
                            SandboxMode.CHALLENGE_BE_THE_ALGO -> {
                                val expected = currentFrame.expectedUserAction
                                if (expected is ExpectedAction.RotateSubtree) {
                                    onIntent(
                                        SandboxIntent.SubmitChallengeAction(
                                            ExpectedAction.RotateSubtree(nodeId, expected.direction)
                                        )
                                    )
                                } else {
                                    onIntent(
                                        SandboxIntent.SubmitChallengeAction(ExpectedAction.SelectBranch(nodeId))
                                    )
                                }
                            }
                            SandboxMode.PLAYBACK -> Unit
                        }
                    },
                    onGhostSlotTap = { parentId, isLeft ->
                        if (state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO) {
                            val side = if (isLeft) "LEFT" else "RIGHT"
                            onIntent(
                                SandboxIntent.SubmitChallengeAction(
                                    ExpectedAction.SelectBranch("$parentId:$side")
                                )
                            )
                        }
                    },
                    callouts = callouts
                )
            }
            is VisualStructureState.SpatialGridGraphState -> {
                SpatialGridGraphCanvas(
                    state = structure,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = safePadding,
                    customActions = canvasActions,
                    accessibilityLens = state.experienceLens,
                    onCellTap = { row, col ->
                        when (state.sandboxMode) {
                            SandboxMode.DIRECT_EDIT -> onIntent(SandboxIntent.DirectEditGridCell(row, col))
                            SandboxMode.CHALLENGE_BE_THE_ALGO -> {
                                val resolvedId = resolveGridCellPredictVertexId(structure, row, col)
                                onIntent(
                                    SandboxIntent.SubmitChallengeAction(
                                        ExpectedAction.ExpandFrontierNode(resolvedId)
                                    )
                                )
                            }
                            SandboxMode.PLAYBACK -> Unit
                        }
                    },
                    onCellDragPaint = { row, col ->
                        if (state.sandboxMode == SandboxMode.DIRECT_EDIT) {
                            onIntent(SandboxIntent.DirectEditGridCell(row, col))
                        }
                    },
                    onVertexTap = { vertexId ->
                        if (state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO) {
                            onIntent(
                                SandboxIntent.SubmitChallengeAction(
                                    ExpectedAction.ExpandFrontierNode(vertexId)
                                )
                            )
                        }
                    },
                    callouts = callouts
                )
            }
            null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Initializing sequence frames...",
                        style = typography.bodyMedium,
                        color = colors.textTelemetry
                    )
                }
            }
        }
    }
}

@Composable
private fun SandboxControlZones(
    state: SandboxUiState,
    onIntent: (SandboxIntent) -> Unit,
    hazeState: HazeState,
    codeInitiallyExpanded: Boolean,
    modifier: Modifier = Modifier
) {
    val currentFrame = state.currentFrame
    val narrative = currentFrame?.narrative ?: StepNarrative.EMPTY
    val codeSync = currentFrame?.codeSync

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Zone 4: Live Step Reasoning Card ("The Why HUD" — Polite LiveRegion throttled at >= 2.0x play)
        StepReasoningCard(
            narrative = narrative,
            isExpanded = state.isReasoningExpanded,
            isPredictMode = state.sandboxMode == SandboxMode.CHALLENGE_BE_THE_ALGO,
            hasExpectedAction = currentFrame?.expectedUserAction != null,
            diagnosticError = state.lastDiagnosticError,
            onToggleExpanded = { onIntent(SandboxIntent.ToggleReasoningExpanded) },
            hazeState = hazeState,
            experienceLens = state.experienceLens,
            stepIndex = state.currentFrameIndex,
            totalFrames = state.totalFrames,
            announceLiveRegion = !(state.isPlaying && state.playbackSpeed >= 2.0f)
        )

        // Zone 5: Theory-First Progressive Code Disclosure in EVERYDAY lens; docked LiveCodeTraceSheet in TECHNICAL_CODE
        if (shouldShowCodeTraceSheet(state)) {
            LiveCodeTraceSheet(
                codeSpec = state.codeSpec,
                languageMode = state.codeLanguageMode,
                plainLineIndex = codeSync?.plainLineIndex ?: 1,
                kotlinLineIndex = codeSync?.kotlinLineIndex ?: 1,
                variableWatches = codeSync?.variableWatches ?: persistentListOf(),
                onLanguageModeChange = { mode -> onIntent(SandboxIntent.SetCodeLanguageMode(mode)) },
                initiallyExpanded = codeInitiallyExpanded || state.isCodeBridgeRevealed,
                hazeState = hazeState,
                onHideCode = if (state.experienceLens == ExperienceLens.EVERYDAY) {
                    { onIntent(SandboxIntent.SetCodeBridgeRevealed(false)) }
                } else {
                    null
                }
            )
        } else {
            ProgressiveCodeBridgeBar(
                onRevealCode = { onIntent(SandboxIntent.SetCodeBridgeRevealed(true)) },
                onOpenGlossary = { onIntent(SandboxIntent.OpenTopicGuide(TopicGuideTab.CS_BRIDGE)) }
            )
        }

        // Zone 6: Mode-Driven Action Dock (LEARN scrubber / BUILD workbench / PREDICT decision pills)
        when (state.sandboxMode) {
            SandboxMode.PLAYBACK -> {
                TimelineScrubberDock(
                    currentStep = state.currentFrameIndex,
                    totalSteps = state.totalFrames,
                    isPlaying = state.isPlaying,
                    playbackSpeed = state.playbackSpeed,
                    onPlayPauseToggle = { onIntent(SandboxIntent.TogglePlayPause) },
                    onStepForward = { onIntent(SandboxIntent.StepForward) },
                    onStepBackward = { onIntent(SandboxIntent.StepBackward) },
                    onSeekToStep = { step -> onIntent(SandboxIntent.SeekToStep(step)) },
                    onSpeedChange = { speed -> onIntent(SandboxIntent.SetSpeed(speed)) },
                    hazeState = hazeState
                )
            }
            SandboxMode.DIRECT_EDIT -> {
                BuildModeWorkbenchDock(
                    state = state,
                    onIntent = onIntent,
                    hazeState = hazeState
                )
            }
            SandboxMode.CHALLENGE_BE_THE_ALGO -> {
                PredictDecisionDock(
                    state = state,
                    onIntent = onIntent,
                    hazeState = hazeState
                )
            }
        }
    }
}

@Composable
private fun ProgressiveCodeBridgeBar(
    onRevealCode: () -> Unit,
    onOpenGlossary: () -> Unit
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceGlass)
            .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .unravelAccessibleClick(
                    contentDescription = "Next Step: Reveal CS terms and step-by-step code drawer",
                    role = Role.Button,
                    onClick = onRevealCode
                )
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "Next Step: CS Terms & Code ▸",
                style = typography.pillLabelAccessible.copy(
                    color = colors.electricVioletBright,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(colors.structuralSlateMuted)
                .border(1.dp, colors.surfaceGlassBorder, RoundedCornerShape(8.dp))
                .unravelAccessibleClick(
                    contentDescription = "Open Concept-to-CS vocabulary bridge glossary",
                    role = Role.Button,
                    onClick = onOpenGlossary
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Bridge",
                style = typography.pillLabelAccessible.copy(color = colors.textTelemetry)
            )
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    contentDescription: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = UnravelTheme.colors
    val typography = UnravelTheme.typography

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) colors.electricVioletBright else Color.Transparent)
            .unravelAccessibleClick(
                contentDescription = contentDescription,
                role = Role.Tab,
                stateDescription = if (isSelected) "Selected" else "Not selected",
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = typography.pillLabelAccessible.copy(
                color = if (isSelected) colors.textPrimary else colors.textTelemetry,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

@Preview(name = "Sandbox Screen - 6-Zone Dark")
@Composable
private fun SandboxScreenPreview() {
    UnravelTheme {
        SandboxContent(
            state = SandboxUiState(
                algorithmId = AlgorithmId.TWO_POINTERS,
                totalFrames = 25,
                currentFrameIndex = 4,
                playbackSpeed = 1.0f,
                sandboxMode = SandboxMode.PLAYBACK,
                codeSnippet = "var left = 0, right = n - 1"
            ),
            onIntent = {}
        )
    }
}
