package com.unravel.core.engine.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.Serializable

/**
 * Semantic category describing the mechanical operation occurring on an [AlgorithmFrame].
 */
@Serializable
enum class StepActionCategory {
    SETUP,
    COMPARE,
    BRANCH,
    SWAP,
    WRITE,
    POINTER_ADVANCE,
    WINDOW_SLIDE,
    DIVIDE,
    MERGE,
    ROTATE,
    ENQUEUE_PUSH,
    DEQUEUE_POP,
    RELAX_EDGE,
    BACKTRACK,
    INVARIANT_LOCKED,
    TERMINATED
}

/**
 * Semantic color/emphasis intent mapped by `:core:design-system` tokens.
 */
@Serializable
enum class SemanticTone {
    NEUTRAL,
    FOCUS_VIOLET,
    MUTATION_CORAL,
    RESOLVED_MINT
}

/**
 * Spatial anchor specifying where a [CanvasCallout] attaches on any of the 4 sandbox canvases.
 */
@Serializable
sealed interface CalloutAnchor {
    @Serializable
    data class PairIndices(val indexA: Int, val indexB: Int) : CalloutAnchor

    @Serializable
    data class SingleIndex(val index: Int) : CalloutAnchor

    @Serializable
    data class NodeId(val nodeId: String) : CalloutAnchor

    @Serializable
    data class Edge(val fromId: String, val toId: String) : CalloutAnchor

    @Serializable
    data class HorizontalThreshold(val value: Int) : CalloutAnchor
}

/**
 * Compact spatial annotation rendered directly beside active data-structure elements.
 */
@Serializable
data class CanvasCallout(
    val label: String,
    val anchor: CalloutAnchor,
    val tone: SemanticTone = SemanticTone.FOCUS_VIOLET
)

/**
 * Causal explanation attached to every [AlgorithmFrame].
 * Strings are intentionally concise (JC-50) to preserve the < 2 MB frame trace heap ceiling.
 */
@Serializable
data class StepNarrative(
    val category: StepActionCategory = StepActionCategory.SETUP,
    val phaseTitle: String = "",
    val headline: String = "",
    val causalReason: String = "",
    val challengePrompt: String? = null,
    val challengeWrongHint: String? = null,
    val canvasCallouts: @Serializable(with = ImmutableListSerializer::class) ImmutableList<CanvasCallout> = persistentListOf()
) {
    companion object {
        val EMPTY = StepNarrative()
    }
}

/**
 * Domain-meaningful variable watch entry displayed in Live Code Trace.
 * Never carries raw UUIDs or internal object identifiers.
 */
@Serializable
data class VariableWatch(
    val name: String,
    val displayValue: String,
    val tone: SemanticTone = SemanticTone.NEUTRAL
)

/**
 * Code display language mode for Live Code Trace (PLAIN_LOGIC default for beginners).
 */
@Serializable
enum class CodeLanguageMode {
    PLAIN_LOGIC,
    KOTLIN
}

/**
 * Single-source-of-truth dual-language code specification owned by `:core:dsa-engine` (SP-3).
 */
@Serializable
data class AlgorithmCodeSpec(
    val plainLogicLines: @Serializable(with = ImmutableListSerializer::class) ImmutableList<String>,
    val kotlinCodeLines: @Serializable(with = ImmutableListSerializer::class) ImmutableList<String>
) {
    fun linesFor(mode: CodeLanguageMode): ImmutableList<String> = when (mode) {
        CodeLanguageMode.PLAIN_LOGIC -> plainLogicLines
        CodeLanguageMode.KOTLIN -> kotlinCodeLines
    }
}

/**
 * Selectable sub-algorithm or sub-operation variant under a canonical [AlgorithmId] (JC-44).
 */
@Serializable
data class AlgorithmVariantSpec(
    val variantId: String,
    val label: String,
    val shortDescription: String,
    val codeSpec: AlgorithmCodeSpec
)

/**
 * Progressive comprehension lens controlling whether Unravel speaks in everyday human English
 * (Stage 1 default) or CS terminology + synchronized code (Stage 3) (WP-89 / JC-57).
 */
@Serializable
enum class ExperienceLens {
    EVERYDAY,
    TECHNICAL_CODE
}

/**
 * Concept-to-CS vocabulary bridge entry translating an everyday human phrase into its
 * canonical Computer Science term and code expression (WP-89 / Blueprint §1.2).
 */
@Serializable
data class BridgeTerm(
    val everydayTerm: String,
    val csTerm: String,
    val plainMeaning: String,
    val codeSnippetHint: String
)

/**
 * Static pedagogical metadata and conceptual primer for an [AlgorithmId] (stored once, 0 bytes per frame).
 */
@Serializable
data class AlgorithmConceptBlueprint(
    val algorithmId: AlgorithmId,
    val tagline: String,
    val mentalModelAnalogy: String,
    val coreInvariantRule: String,
    val tieBreakerSummary: String,
    val worstCaseTrigger: String,
    val variants: @Serializable(with = ImmutableListSerializer::class) ImmutableList<AlgorithmVariantSpec>,
    val everydaySubtitle: String = "",
    val everydayAnalogy: String = "",
    val goldenRulePlain: String = "",
    val tieRulePlain: String = "",
    val speedIntuitionPlain: String = "",
    val bridgeTerms: @Serializable(with = ImmutableListSerializer::class) ImmutableList<BridgeTerm> = persistentListOf()
) {
    val defaultVariant: AlgorithmVariantSpec
        get() = variants.first()

    fun variantOrDefault(variantId: String?): AlgorithmVariantSpec {
        if (variantId.isNullOrBlank()) return defaultVariant
        return variants.firstOrNull { it.variantId == variantId } ?: defaultVariant
    }
}
