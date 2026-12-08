package com.unravel.feature.sandbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unravel.core.database.dao.SkillNodeDao
import com.unravel.core.database.model.ActiveSessionPreferences
import com.unravel.core.database.repository.SessionRepository
import com.unravel.core.engine.generator.InputPreset
import com.unravel.core.engine.generator.InputPresetGenerator
import com.unravel.core.engine.layout.GraphLayoutEngine
import com.unravel.core.engine.model.AlgorithmBlueprintRegistry
import com.unravel.core.engine.model.AlgorithmId
import com.unravel.core.engine.model.ArrayNode
import com.unravel.core.engine.model.CodeLanguageMode
import com.unravel.core.engine.model.ExpectedAction
import com.unravel.core.engine.model.ExperienceLens
import com.unravel.core.engine.model.TreeNode
import com.unravel.core.engine.model.VisualStructureState
import com.unravel.core.engine.validator.ChallengeValidator
import com.unravel.core.engine.validator.ValidationResult
import com.unravel.feature.sandbox.engine.AlgorithmCatalog
import com.unravel.feature.sandbox.model.BuildGridTool
import com.unravel.feature.sandbox.model.SandboxIntent
import com.unravel.feature.sandbox.model.SandboxMode
import com.unravel.feature.sandbox.model.SandboxUiState
import com.unravel.feature.sandbox.model.TopicGuideTab
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * MVI ViewModel managing interactive sandbox state, frame ticker coroutines,
 * sub-variants, dual-language code specs, 4-canvas BUILD mutators, PREDICT auto-advance,
 * Concept Blueprint auto-presentation, and Room/DataStore persistence (WP-70).
 */
@OptIn(ExperimentalUuidApi::class)
class SandboxViewModel(
    initialAlgorithmId: AlgorithmId = AlgorithmId.TWO_POINTERS,
    initialPreset: InputPreset = InputPreset.RANDOM,
    private val sessionRepository: SessionRepository? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val skillNodeDao: SkillNodeDao? = null,
    resumeSession: Boolean = true
) : ViewModel() {

    private val _uiState: MutableStateFlow<SandboxUiState>
    val uiState: StateFlow<SandboxUiState>

    private var tickerJob: Job? = null
    private var rejectionPulseJob: Job? = null
    private var predictAutoAdvanceJob: Job? = null

    companion object {
        const val BASE_INTERVAL_MS = 800L
        const val REJECTION_PULSE_DURATION_MS = 400L
        const val PREDICT_AUTO_ADVANCE_MS = 280L
    }

    init {
        val blueprint = AlgorithmBlueprintRegistry.getBlueprint(initialAlgorithmId)
        val savedSession = sessionRepository?.getActiveSession()
        val canResume = resumeSession && savedSession != null && savedSession.algorithmId == initialAlgorithmId.id

        val restoredVariantId = if (canResume && savedSession.selectedVariantId.isNotBlank()) {
            blueprint.variantOrDefault(savedSession.selectedVariantId).variantId
        } else {
            blueprint.defaultVariant.variantId
        }
        val restoredCodeLang = savedSession?.codeLanguageMode?.let { modeName ->
            runCatching { CodeLanguageMode.valueOf(modeName) }.getOrDefault(CodeLanguageMode.PLAIN_LOGIC)
        } ?: CodeLanguageMode.PLAIN_LOGIC
        val restoredLens = savedSession?.experienceLens?.let { lensName ->
            runCatching { ExperienceLens.valueOf(lensName) }.getOrDefault(ExperienceLens.EVERYDAY)
        } ?: ExperienceLens.EVERYDAY
        val restoredCalmMotion = savedSession?.calmMotionEnabled ?: false
        val restoredColorBlind = savedSession?.colorBlindSymbolsEnabled ?: true
        val restoredHaptics = savedSession?.hapticsEnabled ?: true

        val codeSpec = blueprint.variantOrDefault(restoredVariantId).codeSpec
        val initialFrames = AlgorithmCatalog.generateFrames(
            algorithmId = initialAlgorithmId,
            preset = initialPreset,
            variantId = restoredVariantId,
            lens = restoredLens
        )

        val restoredStep = if (canResume && initialFrames.isNotEmpty()) {
            savedSession.stepIndex.coerceIn(0, initialFrames.lastIndex)
        } else {
            0
        }
        val restoredSpeed = if (canResume && savedSession.playbackSpeed > 0f) {
            savedSession.playbackSpeed
        } else {
            1.0f
        }

        val initialState = SandboxUiState(
            algorithmId = initialAlgorithmId,
            category = initialAlgorithmId.category,
            currentFrameIndex = restoredStep,
            totalFrames = initialFrames.size,
            currentFrame = initialFrames.getOrNull(restoredStep),
            isPlaying = false,
            playbackSpeed = restoredSpeed,
            sandboxMode = SandboxMode.PLAYBACK,
            challengeStreak = 0,
            rejectionPulse = false,
            frames = initialFrames,
            codeSnippet = codeSpec.linesFor(restoredCodeLang).joinToString("\n"),
            activePreset = initialPreset,
            activeVariantId = restoredVariantId,
            availableVariants = blueprint.variants,
            conceptBlueprint = blueprint,
            codeSpec = codeSpec,
            codeLanguageMode = restoredCodeLang,
            isConceptSheetVisible = false,
            experienceLens = restoredLens,
            calmMotionEnabled = restoredCalmMotion,
            colorBlindSymbolsEnabled = restoredColorBlind,
            hapticsEnabled = restoredHaptics
        )

        _uiState = MutableStateFlow(initialState)
        uiState = _uiState.asStateFlow()

        // Auto-open Concept Blueprint once on first visit when hasSeenConceptBlueprint == false
        checkAutoShowConceptBlueprint(initialAlgorithmId)
    }

    private fun checkAutoShowConceptBlueprint(algorithmId: AlgorithmId) {
        val dao = skillNodeDao ?: return
        viewModelScope.launch(dispatcher) {
            val node = runCatching { dao.getSkillNodeById(algorithmId.id) }.getOrNull()
            if (node != null && !node.hasSeenConceptBlueprint) {
                _uiState.update { it.copy(isConceptSheetVisible = true) }
            }
        }
    }

    fun processIntent(intent: SandboxIntent) {
        when (intent) {
            SandboxIntent.Play -> startPlayback()
            SandboxIntent.Pause -> pausePlayback()
            SandboxIntent.TogglePlayPause -> {
                if (_uiState.value.isPlaying) pausePlayback() else startPlayback()
            }
            SandboxIntent.StepForward -> stepForward()
            SandboxIntent.StepBackward -> stepBackward()
            is SandboxIntent.SeekToStep -> seekToStep(intent.step)
            is SandboxIntent.SetSpeed -> setSpeed(intent.speed)
            is SandboxIntent.SetMode -> setMode(intent.mode)
            is SandboxIntent.SubmitChallengeAction -> submitChallengeAction(intent.action)
            is SandboxIntent.ResetDataset -> resetDataset(intent.preset)
            is SandboxIntent.SelectAlgorithm -> selectAlgorithm(intent.algorithmId)
            SandboxIntent.CheckpointSession -> checkpointSession()
            is SandboxIntent.DirectEditArrayValue -> directEditArrayValue(intent.index, intent.newValue)
            is SandboxIntent.DirectEditSwap -> directEditSwap(intent.indexA, intent.indexB)
            is SandboxIntent.ToggleGridObstacle -> toggleGridObstacle(intent.row, intent.col)
            is SandboxIntent.SelectVariant -> selectVariant(intent.variantId)
            is SandboxIntent.SetCodeLanguageMode -> setCodeLanguageMode(intent.mode)
            is SandboxIntent.ToggleConceptSheet -> {
                _uiState.update { it.copy(isConceptSheetVisible = intent.visible) }
                if (!intent.visible) persistBlueprintSeen()
            }
            SandboxIntent.DismissConceptSheet -> {
                _uiState.update { it.copy(isConceptSheetVisible = false) }
                persistBlueprintSeen()
            }
            SandboxIntent.ToggleReasoningExpanded -> {
                _uiState.update { it.copy(isReasoningExpanded = !it.isReasoningExpanded) }
            }
            is SandboxIntent.DismissModeBanner -> {
                _uiState.update {
                    it.copy(dismissedModeBanners = (it.dismissedModeBanners + intent.mode).toImmutableSet())
                }
            }
            SandboxIntent.RevealPredictHint -> {
                _uiState.update { it.copy(isHintRevealed = true) }
            }
            SandboxIntent.CommitBuildAndUnravel -> {
                pausePlayback()
                _uiState.update {
                    it.copy(
                        sandboxMode = SandboxMode.PLAYBACK,
                        currentFrameIndex = 0,
                        currentFrame = it.frames.firstOrNull(),
                        isPlaying = false
                    )
                }
            }
            SandboxIntent.LoadWorstCaseInBuild -> {
                _uiState.update { it.copy(isConceptSheetVisible = false) }
                persistBlueprintSeen()
                val worstPreset = when (_uiState.value.algorithmId) {
                    AlgorithmId.BST_OPERATIONS -> InputPreset.NEARLY_SORTED
                    else -> InputPreset.REVERSED
                }
                resetDataset(worstPreset)
                setMode(SandboxMode.DIRECT_EDIT)
            }
            SandboxIntent.DirectEditAddArrayElement -> directEditAddArrayElement()
            SandboxIntent.DirectEditRemoveArrayElement -> directEditRemoveArrayElement()
            is SandboxIntent.DirectEditAdjustTarget -> directEditAdjustTarget(intent.delta)
            is SandboxIntent.DirectEditInsertTreeNode -> directEditInsertTreeNode(intent.value)
            is SandboxIntent.DirectEditDeleteTreeNode -> directEditDeleteTreeNode(intent.nodeId)
            is SandboxIntent.DirectEditPushLinkedNode -> directEditPushLinkedNode(intent.value)
            SandboxIntent.DirectEditPopLinkedNode -> directEditPopLinkedNode()
            is SandboxIntent.DirectEditSetCycleEntry -> directEditSetCycleEntry(intent.nodeId)
            is SandboxIntent.SelectBuildGridTool -> {
                _uiState.update { it.copy(buildGridTool = intent.tool) }
            }
            is SandboxIntent.DirectEditGridCell -> directEditGridCell(intent.row, intent.col)
            is SandboxIntent.OpenTopicGuide -> {
                _uiState.update {
                    it.copy(
                        isConceptSheetVisible = true,
                        activeGuideTab = intent.initialTab
                    )
                }
            }
            is SandboxIntent.SelectTopicGuideTab -> {
                _uiState.update { it.copy(activeGuideTab = intent.tab) }
            }
            SandboxIntent.RestoreInlineModeTips -> {
                _uiState.update { it.copy(dismissedModeBanners = persistentSetOf()) }
            }
            SandboxIntent.OpenCodeBridgeFromGuide -> {
                _uiState.update {
                    it.copy(
                        isConceptSheetVisible = false,
                        isCodeBridgeRevealed = true
                    )
                }
                persistBlueprintSeen()
            }
            is SandboxIntent.SetCodeBridgeRevealed -> {
                _uiState.update { it.copy(isCodeBridgeRevealed = intent.revealed) }
            }
            is SandboxIntent.SetExperienceLens -> setExperienceLens(intent.lens)
            is SandboxIntent.SetCalmMotionEnabled -> {
                _uiState.update { it.copy(calmMotionEnabled = intent.enabled) }
                viewModelScope.launch(dispatcher) {
                    sessionRepository?.setCalmMotionEnabled(intent.enabled)
                }
            }
            is SandboxIntent.SetColorBlindSymbolsEnabled -> {
                _uiState.update { it.copy(colorBlindSymbolsEnabled = intent.enabled) }
                viewModelScope.launch(dispatcher) {
                    sessionRepository?.setColorBlindSymbolsEnabled(intent.enabled)
                }
            }
            is SandboxIntent.SetHapticsEnabled -> {
                _uiState.update { it.copy(hapticsEnabled = intent.enabled) }
                viewModelScope.launch(dispatcher) {
                    sessionRepository?.setHapticsEnabled(intent.enabled)
                }
            }
            is SandboxIntent.ToggleAccessibilitySheet -> {
                _uiState.update { it.copy(isAccessibilitySheetVisible = intent.visible) }
            }
        }
    }

    fun onIntent(intent: SandboxIntent) = processIntent(intent)

    fun onLifecyclePause() {
        pausePlayback()
        checkpointSession()
    }

    private fun persistBlueprintSeen() {
        val dao = skillNodeDao ?: return
        val algoId = _uiState.value.algorithmId.id
        viewModelScope.launch(dispatcher) {
            runCatching { dao.markConceptBlueprintSeen(algoId) }
        }
    }

    private fun checkAndMarkGuidedLearnCompleted(frameIndex: Int, totalFrames: Int, mode: SandboxMode) {
        if (mode == SandboxMode.PLAYBACK && totalFrames > 0 && frameIndex >= totalFrames - 1) {
            val dao = skillNodeDao ?: return
            val algoId = _uiState.value.algorithmId.id
            viewModelScope.launch(dispatcher) {
                runCatching { dao.markGuidedLearnCompleted(algoId) }
            }
        }
    }

    private fun startPlayback() {
        predictAutoAdvanceJob?.cancel()
        val currentState = _uiState.value
        if (currentState.frames.isEmpty()) return

        val startIndex = if (currentState.currentFrameIndex >= currentState.totalFrames - 1) {
            0
        } else {
            currentState.currentFrameIndex
        }

        _uiState.update {
            it.copy(
                isPlaying = true,
                currentFrameIndex = startIndex,
                currentFrame = it.frames.getOrNull(startIndex)
            )
        }

        launchTicker()
    }

    private fun pausePlayback() {
        tickerJob?.cancel()
        tickerJob = null
        predictAutoAdvanceJob?.cancel()
        predictAutoAdvanceJob = null
        _uiState.update { it.copy(isPlaying = false) }
    }

    private fun launchTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch(dispatcher) {
            while (isActive && _uiState.value.isPlaying) {
                val speed = _uiState.value.playbackSpeed.coerceAtLeast(0.1f)
                val interval = (BASE_INTERVAL_MS / speed).toLong()
                delay(interval)

                val state = _uiState.value
                if (!state.isPlaying) break

                val nextIndex = state.currentFrameIndex + 1
                if (nextIndex < state.totalFrames) {
                    _uiState.update {
                        it.copy(
                            currentFrameIndex = nextIndex,
                            currentFrame = it.frames[nextIndex]
                        )
                    }
                    checkAndMarkGuidedLearnCompleted(nextIndex, state.totalFrames, state.sandboxMode)
                } else {
                    _uiState.update { it.copy(isPlaying = false) }
                    checkAndMarkGuidedLearnCompleted(state.currentFrameIndex, state.totalFrames, state.sandboxMode)
                    break
                }
            }
        }
    }

    private fun stepForward() {
        pausePlayback()
        _uiState.update { state ->
            if (state.frames.isEmpty()) return@update state
            val nextIndex = (state.currentFrameIndex + 1).coerceAtMost(state.totalFrames - 1)
            checkAndMarkGuidedLearnCompleted(nextIndex, state.totalFrames, state.sandboxMode)
            state.copy(
                currentFrameIndex = nextIndex,
                currentFrame = state.frames[nextIndex],
                isPlaying = false,
                lastDiagnosticError = null,
                consecutiveMissesOnFrame = 0,
                isHintRevealed = false
            )
        }
    }

    private fun stepBackward() {
        pausePlayback()
        _uiState.update { state ->
            if (state.frames.isEmpty()) return@update state
            val prevIndex = (state.currentFrameIndex - 1).coerceAtLeast(0)
            state.copy(
                currentFrameIndex = prevIndex,
                currentFrame = state.frames[prevIndex],
                isPlaying = false,
                lastDiagnosticError = null,
                consecutiveMissesOnFrame = 0,
                isHintRevealed = false
            )
        }
    }

    private fun seekToStep(step: Int) {
        pausePlayback()
        _uiState.update { state ->
            if (state.frames.isEmpty()) return@update state
            val target = step.coerceIn(0, state.totalFrames - 1)
            checkAndMarkGuidedLearnCompleted(target, state.totalFrames, state.sandboxMode)
            state.copy(
                currentFrameIndex = target,
                currentFrame = state.frames[target],
                isPlaying = false,
                lastDiagnosticError = null,
                consecutiveMissesOnFrame = 0,
                isHintRevealed = false
            )
        }
    }

    private fun setSpeed(speed: Float) {
        val validSpeed = speed.coerceIn(0.25f, 4.0f)
        _uiState.update { it.copy(playbackSpeed = validSpeed) }
        if (_uiState.value.isPlaying) {
            launchTicker()
        }
    }

    private fun setMode(mode: SandboxMode) {
        pausePlayback()
        _uiState.update {
            it.copy(
                sandboxMode = mode,
                isPlaying = false,
                lastDiagnosticError = null,
                consecutiveMissesOnFrame = 0,
                isHintRevealed = false
            )
        }
        if (mode == SandboxMode.CHALLENGE_BE_THE_ALGO) {
            schedulePredictAutoAdvanceToNextCheckpoint()
        }
    }

    /**
     * Smoothly advances through passive bookkeeping frames (`expectedUserAction == null`)
     * in PREDICT mode until landing on the next decision checkpoint (`JC-46`).
     */
    private fun schedulePredictAutoAdvanceToNextCheckpoint() {
        predictAutoAdvanceJob?.cancel()
        predictAutoAdvanceJob = viewModelScope.launch(dispatcher) {
            while (isActive) {
                val state = _uiState.value
                if (state.sandboxMode != SandboxMode.CHALLENGE_BE_THE_ALGO) break
                val frame = state.currentFrame ?: break
                if (frame.expectedUserAction != null) break
                if (state.currentFrameIndex >= state.totalFrames - 1) break

                delay(PREDICT_AUTO_ADVANCE_MS)
                val latest = _uiState.value
                if (latest.sandboxMode != SandboxMode.CHALLENGE_BE_THE_ALGO) break
                if (latest.currentFrame?.expectedUserAction != null) break
                val nextIdx = (latest.currentFrameIndex + 1).coerceAtMost(latest.totalFrames - 1)
                _uiState.update {
                    it.copy(
                        currentFrameIndex = nextIdx,
                        currentFrame = it.frames.getOrNull(nextIdx)
                    )
                }
            }
        }
    }

    private fun submitChallengeAction(action: ExpectedAction) {
        val currentFrame = _uiState.value.currentFrame ?: return
        val validationResult = ChallengeValidator.validateAction(currentFrame, action)

        when (validationResult) {
            is ValidationResult.Valid -> {
                rejectionPulseJob?.cancel()
                val nextIndex = validationResult.nextFrameIndex.coerceIn(0, _uiState.value.totalFrames - 1)
                _uiState.update { state ->
                    state.copy(
                        currentFrameIndex = nextIndex,
                        currentFrame = state.frames.getOrNull(nextIndex),
                        challengeStreak = state.challengeStreak + 1,
                        challengeAttemptsTotal = state.challengeAttemptsTotal + 1,
                        challengeAttemptsCorrect = state.challengeAttemptsCorrect + 1,
                        rejectionPulse = false,
                        lastDiagnosticError = null,
                        consecutiveMissesOnFrame = 0,
                        isHintRevealed = false
                    )
                }
                checkAndPersistPredictMastery()
                schedulePredictAutoAdvanceToNextCheckpoint()
            }
            is ValidationResult.Invalid -> {
                val diagnosticHint = currentFrame.narrative.challengeWrongHint
                    ?: validationResult.reason
                _uiState.update { state ->
                    state.copy(
                        challengeStreak = 0,
                        challengeAttemptsTotal = state.challengeAttemptsTotal + 1,
                        rejectionPulse = true,
                        lastDiagnosticError = diagnosticHint,
                        consecutiveMissesOnFrame = state.consecutiveMissesOnFrame + 1
                    )
                }
                rejectionPulseJob?.cancel()
                rejectionPulseJob = viewModelScope.launch(dispatcher) {
                    delay(REJECTION_PULSE_DURATION_MS)
                    _uiState.update { it.copy(rejectionPulse = false) }
                }
            }
            ValidationResult.NoActionExpected -> {
                stepForward()
                schedulePredictAutoAdvanceToNextCheckpoint()
            }
        }
    }

    private fun checkAndPersistPredictMastery() {
        val state = _uiState.value
        if (state.sandboxMode != SandboxMode.CHALLENGE_BE_THE_ALGO) return
        if (state.challengeAttemptsTotal < 1) return

        val hasRemainingCheckpoints = (state.currentFrameIndex until state.frames.size).any { idx ->
            state.frames[idx].expectedUserAction != null
        }
        if (hasRemainingCheckpoints) return

        val dao = skillNodeDao ?: return
        val algoId = state.algorithmId.id
        val earnedMastery = state.decisionSyncPercent >= 80
        viewModelScope.launch(dispatcher) {
            dao.markGuidedLearnCompleted(algoId)
            if (earnedMastery) {
                dao.updateMasteryState(algoId, "MASTERED")
            }
        }
    }

    private fun selectVariant(variantId: String) {
        pausePlayback()
        val state = _uiState.value
        val blueprint = state.conceptBlueprint
        val resolvedVariant = blueprint.variantOrDefault(variantId)
        val newFrames = AlgorithmCatalog.generateFrames(
            algorithmId = state.algorithmId,
            preset = state.activePreset,
            variantId = resolvedVariant.variantId,
            lens = state.experienceLens
        )
        _uiState.update {
            it.copy(
                activeVariantId = resolvedVariant.variantId,
                codeSpec = resolvedVariant.codeSpec,
                codeSnippet = resolvedVariant.codeSpec.linesFor(it.codeLanguageMode).joinToString("\n"),
                currentFrameIndex = 0,
                totalFrames = newFrames.size,
                currentFrame = newFrames.firstOrNull(),
                frames = newFrames,
                isPlaying = false,
                challengeStreak = 0,
                lastDiagnosticError = null,
                consecutiveMissesOnFrame = 0,
                isHintRevealed = false
            )
        }
        val repo = sessionRepository ?: return
        viewModelScope.launch(dispatcher) {
            runCatching { repo.setSelectedVariantId(resolvedVariant.variantId) }
        }
    }

    private fun setCodeLanguageMode(mode: CodeLanguageMode) {
        _uiState.update {
            it.copy(
                codeLanguageMode = mode,
                codeSnippet = it.codeSpec.linesFor(mode).joinToString("\n")
            )
        }
        val repo = sessionRepository ?: return
        viewModelScope.launch(dispatcher) {
            runCatching { repo.setCodeLanguageMode(mode.name) }
        }
    }

    private fun setExperienceLens(lens: ExperienceLens) {
        val state = _uiState.value
        val regenerated = AlgorithmCatalog.generateFrames(
            algorithmId = state.algorithmId,
            preset = state.activePreset,
            variantId = state.activeVariantId,
            lens = lens
        )
        val preservedIndex = if (regenerated.isNotEmpty()) {
            state.currentFrameIndex.coerceIn(0, regenerated.lastIndex)
        } else {
            0
        }
        _uiState.update {
            it.copy(
                experienceLens = lens,
                frames = regenerated,
                totalFrames = regenerated.size,
                currentFrameIndex = preservedIndex,
                currentFrame = regenerated.getOrNull(preservedIndex),
                isCodeBridgeRevealed = if (lens == ExperienceLens.EVERYDAY) false else it.isCodeBridgeRevealed
            )
        }
        val repo = sessionRepository ?: return
        viewModelScope.launch(dispatcher) {
            runCatching { repo.setExperienceLens(lens.name) }
        }
    }

    private fun resetDataset(preset: InputPreset?) {
        pausePlayback()
        val state = _uiState.value
        val targetPreset = preset ?: state.activePreset
        val newFrames = AlgorithmCatalog.generateFrames(
            algorithmId = state.algorithmId,
            preset = targetPreset,
            variantId = state.activeVariantId,
            lens = state.experienceLens
        )
        _uiState.update {
            it.copy(
                currentFrameIndex = 0,
                totalFrames = newFrames.size,
                currentFrame = newFrames.firstOrNull(),
                isPlaying = false,
                challengeStreak = 0,
                rejectionPulse = false,
                lastDiagnosticError = null,
                consecutiveMissesOnFrame = 0,
                isHintRevealed = false,
                frames = newFrames,
                activePreset = targetPreset
            )
        }
    }

    private fun selectAlgorithm(algorithmId: AlgorithmId) {
        pausePlayback()
        val blueprint = AlgorithmBlueprintRegistry.getBlueprint(algorithmId)
        val defaultVariant = blueprint.defaultVariant
        val currentLang = _uiState.value.codeLanguageMode
        val newFrames = AlgorithmCatalog.generateFrames(
            algorithmId = algorithmId,
            preset = _uiState.value.activePreset,
            variantId = defaultVariant.variantId,
            lens = _uiState.value.experienceLens
        )
        _uiState.update {
            it.copy(
                algorithmId = algorithmId,
                category = algorithmId.category,
                currentFrameIndex = 0,
                totalFrames = newFrames.size,
                currentFrame = newFrames.firstOrNull(),
                isPlaying = false,
                challengeStreak = 0,
                challengeAttemptsTotal = 0,
                challengeAttemptsCorrect = 0,
                rejectionPulse = false,
                lastDiagnosticError = null,
                consecutiveMissesOnFrame = 0,
                isHintRevealed = false,
                frames = newFrames,
                activeVariantId = defaultVariant.variantId,
                availableVariants = blueprint.variants,
                conceptBlueprint = blueprint,
                codeSpec = defaultVariant.codeSpec,
                codeSnippet = defaultVariant.codeSpec.linesFor(currentLang).joinToString("\n")
            )
        }
        checkAutoShowConceptBlueprint(algorithmId)
    }

    private fun checkpointSession() {
        val state = _uiState.value
        val repo = sessionRepository ?: return
        val existing = repo.getActiveSession()
        viewModelScope.launch(dispatcher) {
            repo.saveActiveSession(
                existing.copy(
                    algorithmId = state.algorithmId.id,
                    stepIndex = state.currentFrameIndex,
                    playbackSpeed = state.playbackSpeed,
                    timestampEpochMs = System.currentTimeMillis(),
                    selectedVariantId = state.activeVariantId,
                    codeLanguageMode = state.codeLanguageMode.name
                )
            )
        }
    }

    private fun applyCustomState(newInitialState: VisualStructureState) {
        val state = _uiState.value
        val newFrames = AlgorithmCatalog.generateFramesWithCustomState(
            algorithmId = state.algorithmId,
            initialState = newInitialState,
            variantId = state.activeVariantId,
            lens = state.experienceLens
        )
        _uiState.update {
            it.copy(
                currentFrameIndex = 0,
                totalFrames = newFrames.size,
                currentFrame = newFrames.firstOrNull(),
                frames = newFrames,
                isPlaying = false
            )
        }
    }

    // =========================================================================
    // BUILD Mode Mutators — All 4 Sandbox Categories (JC-47)
    // =========================================================================

    private fun currentArrayState(): VisualStructureState.ArrayState? =
        (_uiState.value.frames.firstOrNull()?.structureState as? VisualStructureState.ArrayState)
            ?: (_uiState.value.currentFrame?.structureState as? VisualStructureState.ArrayState)

    private fun directEditArrayValue(index: Int, newValue: Int) {
        pausePlayback()
        val currentStructure = currentArrayState() ?: return
        if (index !in 0 until currentStructure.items.size) return

        val newItems = currentStructure.items.toMutableList()
        newItems[index] = newItems[index].copy(value = newValue.coerceIn(1, 99))
        applyCustomState(
            currentStructure.copy(
                items = newItems.toImmutableList(),
                activeIndices = persistentSetOf(),
                mutatingIndices = persistentSetOf(),
                sortedIndices = persistentSetOf(),
                discardedRange = null
            )
        )
    }

    private fun directEditSwap(indexA: Int, indexB: Int) {
        pausePlayback()
        val currentStructure = currentArrayState() ?: return
        if (indexA !in 0 until currentStructure.items.size || indexB !in 0 until currentStructure.items.size) return
        if (indexA == indexB) return

        val newItems = currentStructure.items.toMutableList()
        val temp = newItems[indexA]
        newItems[indexA] = newItems[indexB]
        newItems[indexB] = temp
        applyCustomState(
            currentStructure.copy(
                items = newItems.toImmutableList(),
                activeIndices = persistentSetOf(),
                mutatingIndices = persistentSetOf(),
                sortedIndices = persistentSetOf(),
                discardedRange = null
            )
        )
    }

    private fun directEditAddArrayElement() {
        pausePlayback()
        val currentStructure = currentArrayState() ?: return
        if (currentStructure.items.size >= 16) return
        val nextValue = ((currentStructure.items.lastOrNull()?.value ?: 30) + 13) % 89 + 10
        val newItems = (currentStructure.items + ArrayNode(id = Uuid.random(), value = nextValue)).toImmutableList()
        applyCustomState(
            currentStructure.copy(
                items = newItems,
                activeIndices = persistentSetOf(),
                mutatingIndices = persistentSetOf(),
                sortedIndices = persistentSetOf(),
                discardedRange = null
            )
        )
    }

    private fun directEditRemoveArrayElement() {
        pausePlayback()
        val currentStructure = currentArrayState() ?: return
        if (currentStructure.items.size <= 4) return
        val newItems = currentStructure.items.dropLast(1).toImmutableList()
        applyCustomState(
            currentStructure.copy(
                items = newItems,
                activeIndices = persistentSetOf(),
                mutatingIndices = persistentSetOf(),
                sortedIndices = persistentSetOf(),
                discardedRange = null
            )
        )
    }

    private fun directEditAdjustTarget(delta: Int) {
        pausePlayback()
        val currentStructure = currentArrayState() ?: return
        val currentTarget = currentStructure.targetValue ?: (currentStructure.items.getOrNull(currentStructure.items.size / 2)?.value ?: 50)
        val newTarget = (currentTarget + delta).coerceIn(1, 199)
        applyCustomState(currentStructure.copy(targetValue = newTarget))
    }

    private fun currentTreeValues(): List<Int> {
        val lastTree = (_uiState.value.frames.lastOrNull()?.structureState as? VisualStructureState.HierarchyTreeState)
            ?: (_uiState.value.currentFrame?.structureState as? VisualStructureState.HierarchyTreeState)
        return lastTree?.nodes?.map { it.value } ?: listOf(50, 30, 70, 20, 40)
    }

    private fun directEditInsertTreeNode(value: Int) {
        pausePlayback()
        val existing = currentTreeValues()
        val clamped = value.coerceIn(1, 99)
        if (existing.size >= 15) return
        val updatedValues = if (clamped in existing) existing else existing + clamped
        val isAvl = _uiState.value.algorithmId == AlgorithmId.AVL_ROTATIONS
        applyCustomState(
            VisualStructureState.HierarchyTreeState(
                nodes = updatedValues.map { TreeNode(id = Uuid.random(), value = it) }.toImmutableList(),
                showBalanceMetrics = isAvl
            )
        )
    }

    private fun directEditDeleteTreeNode(nodeId: String) {
        pausePlayback()
        val currTree = (_uiState.value.currentFrame?.structureState as? VisualStructureState.HierarchyTreeState)
            ?: (_uiState.value.frames.lastOrNull()?.structureState as? VisualStructureState.HierarchyTreeState)
            ?: return
        val targetVal = currTree.nodes.firstOrNull { it.id.toString() == nodeId }?.value ?: return
        val remaining = currTree.nodes.map { it.value }.filter { it != targetVal }
        if (remaining.isEmpty()) return
        val isAvl = _uiState.value.algorithmId == AlgorithmId.AVL_ROTATIONS
        applyCustomState(
            VisualStructureState.HierarchyTreeState(
                nodes = remaining.map { TreeNode(id = Uuid.random(), value = it) }.toImmutableList(),
                showBalanceMetrics = isAvl
            )
        )
    }

    private fun currentLinkedState(): VisualStructureState.LinkedNodeState? =
        (_uiState.value.frames.firstOrNull()?.structureState as? VisualStructureState.LinkedNodeState)
            ?: (_uiState.value.currentFrame?.structureState as? VisualStructureState.LinkedNodeState)

    private fun directEditPushLinkedNode(value: Int) {
        pausePlayback()
        val current = currentLinkedState() ?: return
        val existingValues = current.nodes.map { it.value }
        if (existingValues.size >= 10) return
        val newValues = existingValues + value.coerceIn(1, 99)
        val cycleIdx = if (_uiState.value.algorithmId == AlgorithmId.FLOYD_CYCLE && newValues.size >= 4) 2 else null
        applyCustomState(InputPresetGenerator.generateLinkedListState(newValues, cycleEntryIndex = cycleIdx))
    }

    private fun directEditPopLinkedNode() {
        pausePlayback()
        val current = currentLinkedState() ?: return
        val existingValues = current.nodes.map { it.value }
        if (existingValues.size <= 2) return
        val newValues = existingValues.dropLast(1)
        val cycleIdx = if (_uiState.value.algorithmId == AlgorithmId.FLOYD_CYCLE && newValues.size >= 4) 1 else null
        applyCustomState(InputPresetGenerator.generateLinkedListState(newValues, cycleEntryIndex = cycleIdx))
    }

    private fun directEditSetCycleEntry(nodeId: String?) {
        pausePlayback()
        val current = currentLinkedState() ?: return
        val values = current.nodes.map { it.value }
        if (values.size < 2) return
        val entryIdx = if (nodeId == null) null else current.nodes.indexOfFirst { it.id.toString() == nodeId }.takeIf { it >= 0 }
        applyCustomState(InputPresetGenerator.generateLinkedListState(values, cycleEntryIndex = entryIdx))
    }

    private fun toggleGridObstacle(row: Int, col: Int) {
        directEditGridCellWithTool(row, col, BuildGridTool.WALL)
    }

    private fun directEditGridCell(row: Int, col: Int) {
        directEditGridCellWithTool(row, col, _uiState.value.buildGridTool)
    }

    private fun directEditGridCellWithTool(row: Int, col: Int, tool: BuildGridTool) {
        pausePlayback()
        val currentStructure = (_uiState.value.frames.firstOrNull()?.structureState as? VisualStructureState.SpatialGridGraphState)
            ?: (_uiState.value.currentFrame?.structureState as? VisualStructureState.SpatialGridGraphState)
            ?: return
        val rows = (currentStructure.vertices.maxOfOrNull { it.gridRow } ?: 0) + 1
        val cols = (currentStructure.vertices.maxOfOrNull { it.gridCol } ?: 0) + 1
        if (row !in 0 until rows || col !in 0 until cols) return

        val startVertex = currentStructure.vertices.firstOrNull { it.id.toString() == currentStructure.startVertexId }
        val targetVertex = currentStructure.vertices.firstOrNull { it.id.toString() == currentStructure.targetVertexId }
        val startCoord = Pair(startVertex?.gridRow ?: 0, startVertex?.gridCol ?: 0)
        val targetCoord = Pair(targetVertex?.gridRow ?: (rows - 1), targetVertex?.gridCol ?: (cols - 1))
        val tappedCoord = Pair(row, col)

        val currentObstacles = currentStructure.vertices.filter { it.isObstacle }.map { Pair(it.gridRow, it.gridCol) }.toMutableSet()
        val currentWeights = currentStructure.vertices.associate { Pair(it.gridRow, it.gridCol) to it.weight }.toMutableMap()

        var newStart = startCoord
        var newTarget = targetCoord

        when (tool) {
            BuildGridTool.WALL -> {
                if (tappedCoord == startCoord || tappedCoord == targetCoord) return
                if (!currentObstacles.add(tappedCoord)) currentObstacles.remove(tappedCoord)
                currentWeights[tappedCoord] = 1
            }
            BuildGridTool.WEIGHT_3X -> {
                if (tappedCoord == startCoord || tappedCoord == targetCoord) return
                currentObstacles.remove(tappedCoord)
                currentWeights[tappedCoord] = if ((currentWeights[tappedCoord] ?: 1) > 1) 1 else 3
            }
            BuildGridTool.MOVE_START -> {
                if (tappedCoord == targetCoord) return
                currentObstacles.remove(tappedCoord)
                newStart = tappedCoord
            }
            BuildGridTool.MOVE_GOAL -> {
                if (tappedCoord == startCoord) return
                currentObstacles.remove(tappedCoord)
                newTarget = tappedCoord
            }
        }

        val rebuilt = GraphLayoutEngine.layoutGrid(
            rows = rows,
            cols = cols,
            obstacles = currentObstacles,
            startCoord = newStart,
            targetCoord = newTarget
        )
        val weightedVertices = rebuilt.vertices.map { v ->
            val w = currentWeights[Pair(v.gridRow, v.gridCol)] ?: 1
            if (!v.isObstacle && w > 1) v.copy(weight = w) else v
        }.toImmutableList()

        applyCustomState(rebuilt.copy(vertices = weightedVertices))
    }
}
