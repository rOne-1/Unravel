package com.unravel.feature.sandbox.model

import androidx.compose.runtime.Immutable
import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmCodeSpec
import com.unravel.core.engine.model.AlgorithmConceptBlueprint
import com.unravel.core.engine.model.AlgorithmFrame
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.AlgorithmVariantSpec
import com.unravel.core.engine.model.CodeLanguageMode
import com.unravel.core.engine.model.SandboxCategory
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

/**
 * Operating modes for the Unravel interactive sandbox environment (JC-43).
 * Retains canonical enum constants for serialization/test compatibility while exposing
 * beginner-clear V2 labels (`LEARN | BUILD | PREDICT`).
 */
enum class SandboxMode(
    val displayLabel: String,
    val modeDescription: String
) {
    /** Guided observation, step-by-step reasoning, and bidirectional scrubbing. */
    PLAYBACK(
        displayLabel = "LEARN",
        modeDescription = "Watch or scrub step-by-step with live 'Why' causal explanations."
    ),

    /** Direct interactive mutation of input structures & curated stress-test presets. */
    DIRECT_EDIT(
        displayLabel = "BUILD",
        modeDescription = "Reshape data or pick edge-case presets, then tap Unravel."
    ),

    /** Active decision prediction with explicit choices and rule-based error diagnostics. */
    CHALLENGE_BE_THE_ALGO(
        displayLabel = "PREDICT",
        modeDescription = "Predict the algorithm's next decision at each checkpoint."
    )
}

/**
 * Interactive brush tool active in BUILD mode for 2D spatial grids (JC-47).
 */
enum class BuildGridTool(val label: String) {
    WALL("Wall"),
    WEIGHT_3X("Weight 3x"),
    MOVE_START("Start S"),
    MOVE_GOAL("Goal G")
}

/**
 * Immutable UI state model for the V2 Sandbox MVI experience (WP-70).
 */
@Immutable
data class SandboxUiState(
    val algorithmId: AlgorithmId = AlgorithmId.TWO_POINTERS,
    val category: SandboxCategory = AlgorithmId.TWO_POINTERS.category,
    val currentFrameIndex: Int = 0,
    val totalFrames: Int = 0,
    val currentFrame: AlgorithmFrame? = null,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val sandboxMode: SandboxMode = SandboxMode.PLAYBACK,
    val challengeStreak: Int = 0,
    val rejectionPulse: Boolean = false,
    val frames: ImmutableList<AlgorithmFrame> = persistentListOf(),
    val codeSnippet: String = "",
    val activePreset: InputPreset = InputPreset.RANDOM,
    val activeVariantId: String = AlgorithmBlueprintRegistry.getBlueprint(algorithmId).defaultVariant.variantId,
    val availableVariants: ImmutableList<AlgorithmVariantSpec> = AlgorithmBlueprintRegistry.getBlueprint(algorithmId).variants,
    val conceptBlueprint: AlgorithmConceptBlueprint = AlgorithmBlueprintRegistry.getBlueprint(algorithmId),
    val codeSpec: AlgorithmCodeSpec = AlgorithmBlueprintRegistry.getCodeSpec(algorithmId, activeVariantId),
    val codeLanguageMode: CodeLanguageMode = CodeLanguageMode.PLAIN_LOGIC,
    val isConceptSheetVisible: Boolean = false,
    val isReasoningExpanded: Boolean = true,
    val challengeAttemptsTotal: Int = 0,
    val challengeAttemptsCorrect: Int = 0,
    val lastDiagnosticError: String? = null,
    val consecutiveMissesOnFrame: Int = 0,
    val isHintRevealed: Boolean = false,
    val buildGridTool: BuildGridTool = BuildGridTool.WALL,
    val dismissedModeBanners: ImmutableSet<SandboxMode> = persistentSetOf()
) {
    val decisionSyncPercent: Int
        get() = if (challengeAttemptsTotal == 0) 0 else (challengeAttemptsCorrect * 100) / challengeAttemptsTotal
}
