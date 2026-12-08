package com.unravel.feature.sandbox.model

import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.CodeLanguageMode
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.ExperienceLens

/**
 * User and lifecycle intents consumed by [com.unravel.feature.sandbox.SandboxViewModel].
 */
sealed interface SandboxIntent {
    data object Play : SandboxIntent
    data object Pause : SandboxIntent
    data object TogglePlayPause : SandboxIntent
    data object StepForward : SandboxIntent
    data object StepBackward : SandboxIntent
    data class SeekToStep(val step: Int) : SandboxIntent
    data class SetSpeed(val speed: Float) : SandboxIntent
    data class SetMode(val mode: SandboxMode) : SandboxIntent
    data class SubmitChallengeAction(val action: ExpectedAction) : SandboxIntent
    data class ResetDataset(val preset: InputPreset? = null) : SandboxIntent
    data class SelectAlgorithm(val algorithmId: AlgorithmId) : SandboxIntent
    data object CheckpointSession : SandboxIntent

    // Existing Direct Edit intents
    data class DirectEditArrayValue(val index: Int, val newValue: Int) : SandboxIntent
    data class DirectEditSwap(val indexA: Int, val indexB: Int) : SandboxIntent
    data class ToggleGridObstacle(val row: Int, val col: Int) : SandboxIntent

    // V2 Pedagogical, Variant, Code Trace & Orientation intents (WP-70)
    data class SelectVariant(val variantId: String) : SandboxIntent
    data class SetCodeLanguageMode(val mode: CodeLanguageMode) : SandboxIntent
    data class ToggleConceptSheet(val visible: Boolean) : SandboxIntent
    data object DismissConceptSheet : SandboxIntent
    data object ToggleReasoningExpanded : SandboxIntent
    data class DismissModeBanner(val mode: SandboxMode) : SandboxIntent
    data object RevealPredictHint : SandboxIntent
    data object CommitBuildAndUnravel : SandboxIntent
    data object LoadWorstCaseInBuild : SandboxIntent

    // V2 4-Canvas BUILD Workbench mutators (JC-47)
    data object DirectEditAddArrayElement : SandboxIntent
    data object DirectEditRemoveArrayElement : SandboxIntent
    data class DirectEditAdjustTarget(val delta: Int) : SandboxIntent
    data class DirectEditInsertTreeNode(val value: Int) : SandboxIntent
    data class DirectEditDeleteTreeNode(val nodeId: String) : SandboxIntent
    data class DirectEditPushLinkedNode(val value: Int) : SandboxIntent
    data object DirectEditPopLinkedNode : SandboxIntent
    data class DirectEditSetCycleEntry(val nodeId: String?) : SandboxIntent
    data class SelectBuildGridTool(val tool: BuildGridTool) : SandboxIntent
    data class DirectEditGridCell(val row: Int, val col: Int) : SandboxIntent

    // V3 Always-On 3-Tab Guide Hub, Progressive Code Bridge & Accessibility intents (WP-95..WP-97)
    data class OpenTopicGuide(val initialTab: TopicGuideTab = TopicGuideTab.THE_IDEA) : SandboxIntent
    data class SelectTopicGuideTab(val tab: TopicGuideTab) : SandboxIntent
    data object RestoreInlineModeTips : SandboxIntent
    data object OpenCodeBridgeFromGuide : SandboxIntent
    data class SetCodeBridgeRevealed(val revealed: Boolean) : SandboxIntent
    data class SetExperienceLens(val lens: ExperienceLens) : SandboxIntent
    data class SetCalmMotionEnabled(val enabled: Boolean) : SandboxIntent
    data class SetColorBlindSymbolsEnabled(val enabled: Boolean) : SandboxIntent
    data class SetHapticsEnabled(val enabled: Boolean) : SandboxIntent
    data class ToggleAccessibilitySheet(val visible: Boolean) : SandboxIntent
}
