package com.unravel.core.engine.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap

/**
 * Single Source of Truth (SP-3) translating engine traces into the Stage 1
 * [ExperienceLens.EVERYDAY] human-first voice across all 14 algorithms and sub-variants
 * (WP-90 / JC-57 / JC-58).
 *
 * Allocates only the active lens's strings on each returned [AlgorithmFrame] so retained
 * trace heap remains strictly under the < 2 MB ceiling (NFR-02).
 */
object EverydayHumanLensMapper {

    /**
     * Canonical JC-58 banned programmer-shorthand tokens prohibited in [ExperienceLens.EVERYDAY]
     * blueprints, frame narratives, canvas callouts, and pointer labels.
     */
    val BANNED_EVERYDAY_TOKENS: List<String> = listOf(
        "arr[",
        "O(",
        "Lomuto",
        "Hoare",
        "invariant",
        "heuristic",
        "DAG",
        "idx",
        "null",
        "++",
        "--",
        "Priority Queue",
        "LIFO",
        "FIFO",
        "in-order successor",
        "BF:",
        "fScore",
        "gScore",
        "hScore",
        "0-indexed",
        "subarray"
    )

    /**
     * Maps raw programmer pointer keys (`low`, `mid`, `high`, `pivot`, `i`, `j`, `prev`, `curr`, `slow`, `fast`, etc.)
     * into clear, human-friendly role names for [ExperienceLens.EVERYDAY].
     */
    fun mapPointerName(rawKey: String): String = when (rawKey.lowercase()) {
        "low" -> "Start"
        "mid" -> "Middle"
        "high" -> "End"
        "i", "left" -> "Left"
        "j", "right" -> "Right"
        "j+1" -> "Next"
        "pivot" -> "Divider"
        "pivotlocked" -> "Locked"
        "key" -> "Card"
        "prev" -> "Behind"
        "curr" -> "Here"
        "next" -> "Ahead"
        "slow" -> "1-Step"
        "fast" -> "2-Step"
        "top" -> "Top"
        "front", "head" -> "Front"
        "rear", "tail" -> "Back"
        "winstart", "start" -> "Start"
        "winend", "end" -> "End"
        "scan" -> "Check"
        "min" -> "Smallest"
        else -> rawKey.replaceFirstChar { it.uppercaseChar() }
    }

    /**
     * Transforms a generated trace into [ExperienceLens.EVERYDAY] frames with human pointer roles,
     * zero-jargon narratives, and concise (`<= 24` char) everyday canvas callouts.
     */
    fun transformTrace(
        algorithmId: AlgorithmId,
        frames: ImmutableList<AlgorithmFrame>
    ): ImmutableList<AlgorithmFrame> = frames.map { frame ->
        transformFrame(algorithmId, frame)
    }.toImmutableList()

    fun transformFrame(
        algorithmId: AlgorithmId,
        frame: AlgorithmFrame
    ): AlgorithmFrame {
        val mappedStructure = transformStructure(frame.structureState)
        val mappedAction = transformExpectedAction(frame.expectedUserAction)
        val mappedNarrative = transformNarrative(algorithmId, frame.narrative)
        return frame.copy(
            structureState = mappedStructure,
            expectedUserAction = mappedAction,
            narrative = mappedNarrative
        )
    }

    private fun transformStructure(state: VisualStructureState): VisualStructureState = when (state) {
        is VisualStructureState.ArrayState -> {
            if (state.pointers.isEmpty()) state
            else state.copy(
                pointers = state.pointers.entries.associate { (k, v) -> mapPointerName(k) to v }.toImmutableMap()
            )
        }
        is VisualStructureState.LinkedNodeState -> {
            if (state.pointers.isEmpty()) state
            else state.copy(
                pointers = state.pointers.entries.associate { (k, v) -> mapPointerName(k) to v }.toImmutableMap()
            )
        }
        is VisualStructureState.HierarchyTreeState -> state
        is VisualStructureState.SpatialGridGraphState -> state
    }

    private fun transformExpectedAction(action: ExpectedAction?): ExpectedAction? = when (action) {
        is ExpectedAction.MovePointer -> action.copy(pointerName = mapPointerName(action.pointerName))
        else -> action
    }

    private fun transformNarrative(
        algorithmId: AlgorithmId,
        narrative: StepNarrative
    ): StepNarrative = StepNarrative(
        category = narrative.category,
        phaseTitle = humanizeText(narrative.phaseTitle, algorithmId),
        headline = humanizeText(narrative.headline, algorithmId),
        causalReason = humanizeText(narrative.causalReason, algorithmId),
        challengePrompt = narrative.challengePrompt?.let { humanizeText(it, algorithmId) },
        challengeWrongHint = narrative.challengeWrongHint?.let { humanizeText(it, algorithmId) },
        canvasCallouts = narrative.canvasCallouts.map { callout ->
            callout.copy(label = humanizeCalloutLabel(callout.label, algorithmId))
        }.toImmutableList()
    )

    private val arrIndexRegex = Regex("""arr\[([^\]]+)\]""")
    private val sliceRangeRegex = Regex("""\[([^\[\].]+)\.\.([^\[\].]+)\]""")
    private val bareRangeRegex = Regex("""\b([A-Za-z0-9_]+)\.\.([A-Za-z0-9_]+)\b""")
    private val splitCompareRegex = Regex("""<\s*(\d+)\s+and\s+>=\s*(\d+)""")
    private val bfNegativeRegex = Regex("""BF\s*[:=]\s*-(\d+)""", RegexOption.IGNORE_CASE)
    private val bfPositiveRegex = Regex("""BF\s*[:=]\s*\+?(\d+)""", RegexOption.IGNORE_CASE)
    private val absBfRegex = Regex("""\|BF\|\s*<=\s*1""", RegexOption.IGNORE_CASE)
    private val bigORegex = Regex("""O\([^)]+\)""")
    private val gPlusHRegex = Regex("""(\d+)\+(\d+)=(\d+)""")
    private val fghParenRegex = Regex("""\(g=(\d+),\s*h=(\d+),\s*f=(\d+)\)""")
    private val idxWordRegex = Regex("""\bidx\b""", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("""\s{2,}""")

    private fun humanizeBracketIndex(rawExpr: String): String {
        val trimmed = rawExpr.trim()
        if (trimmed.all { it.isDigit() }) {
            return "spot $trimmed"
        }
        val compact = trimmed.replace(" ", "").lowercase()
        return when (compact) {
            "high" -> "the End spot"
            "low" -> "the Start spot"
            "mid" -> "the Middle spot"
            "i", "left" -> "the Left spot"
            "j", "right" -> "the Right spot"
            "j+1" -> "the Next spot"
            "i+1" -> "one spot after Left"
            "high-1" -> "one spot before End"
            "low+1" -> "one spot after Start"
            "mid-1" -> "one spot before Middle"
            "mid+1" -> "one spot after Middle"
            "left+1" -> "one spot after Left"
            "right-1" -> "one spot before Right"
            "pivot" -> "the Divider spot"
            "key" -> "the Card spot"
            "min" -> "the Smallest spot"
            else -> "the ${mapPointerName(trimmed)} spot"
        }
    }

    private fun humanizeRangeEndpoint(rawEndpoint: String): String {
        val trimmed = rawEndpoint.trim()
        if (trimmed.all { it.isDigit() }) return trimmed
        val compact = trimmed.replace(" ", "").lowercase()
        return when (compact) {
            "mid+1" -> "after Middle"
            "mid-1" -> "before Middle"
            "high-1" -> "before End"
            "low+1" -> "after Start"
            else -> mapPointerName(trimmed)
        }
    }

    private fun ensureSentenceCapitalized(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return trimmed
        val first = trimmed[0]
        return if (first.isLetter() && first.isLowerCase()) {
            first.uppercaseChar() + trimmed.substring(1)
        } else {
            trimmed
        }
    }

    /**
     * Converts any technical engine prose into warm, plain everyday English free of all JC-58 tokens.
     */
    fun humanizeText(raw: String, algorithmId: AlgorithmId = AlgorithmId.TWO_POINTERS): String {
        if (raw.isBlank()) return raw
        var text = raw

        // 1. Specific algorithmic phrases first
        text = text.replace("Priority Queue", "waiting list", ignoreCase = true)
        text = text.replace("in-order successor", "smallest value on the right", ignoreCase = true)
        text = text.replace("Lomuto partition", "Divider split", ignoreCase = true)
        text = text.replace("Lomuto convention", "our Divider rule", ignoreCase = true)
        text = text.replace("Lomuto pivot", "Divider", ignoreCase = true)
        text = text.replace("Lomuto", "Divider", ignoreCase = true)
        text = text.replace("Hoare", "two-sided", ignoreCase = true)
        text = text.replace("0-indexed", "starting at spot 0", ignoreCase = true)
        text = text.replace("subarray", "group", ignoreCase = true)
        text = text.replace("Subarray", "Group")
        text = text.replace("invariant", "golden rule", ignoreCase = true)
        text = text.replace("heuristic", "compass estimate", ignoreCase = true)
        text = text.replace("DAG", "learning path")
        text = text.replace("LIFO", "last-in, first-out")
        text = text.replace("FIFO", "first-in, first-out")
        text = text.replace("fScore", "total score")
        text = text.replace("gScore", "walked cost")
        text = text.replace("hScore", "distance left")
        text = text.replace("null", "empty", ignoreCase = true)

        // 2. Balance Factor -> natural tilt phrasing
        text = absBfRegex.replace(text, "both sides stay balanced")
        text = bfNegativeRegex.replace(text) { m -> "${m.groupValues[1]} taller on right" }
        text = bfPositiveRegex.replace(text) { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 0
            if (n == 0) "Balanced" else "$n taller on left"
        }
        text = text.replace("BF:", "Tilt ")

        // 3. Grid f = g + h expressions
        text = fghParenRegex.replace(text) { m ->
            "(${m.groupValues[3]} total: ${m.groupValues[1]} walked + ${m.groupValues[2]} left)"
        }
        text = text.replace("f = g + h", "total score (walked + left)")
        text = text.replace("f=g+h", "walked + left")

        // 4. Array brackets, slice ranges, increments, decrements, Big-O, idx
        text = arrIndexRegex.replace(text) { m -> humanizeBracketIndex(m.groupValues[1]) }
        text = sliceRangeRegex.replace(text) { m ->
            val a = m.groupValues[1].trim()
            val b = m.groupValues[2].trim()
            if (a.all { it.isDigit() } && b.all { it.isDigit() }) {
                "spots $a to $b"
            } else {
                "${humanizeRangeEndpoint(a)} to ${humanizeRangeEndpoint(b)}"
            }
        }
        text = bareRangeRegex.replace(text) { m ->
            val a = m.groupValues[1].trim()
            val b = m.groupValues[2].trim()
            if (a.all { it.isDigit() } && b.all { it.isDigit() }) {
                "spots $a to $b"
            } else {
                "${humanizeRangeEndpoint(a)} to ${humanizeRangeEndpoint(b)}"
            }
        }
        text = text.replace("left++", "move Left right")
        text = text.replace("right--", "move Right left")
        text = text.replace("i++", "move Left right")
        text = text.replace("j--", "move Right left")
        text = text.replace("++", " + 1")
        text = text.replace("--", " - 1")
        text = idxWordRegex.replace(text, "spot")
        text = bigORegex.replace(text) { match ->
            when (match.value) {
                "O(1)" -> "1 instant step"
                "O(log n)" -> "fast halving"
                "O(n)" -> "one single sweep"
                "O(n log n)" -> "fast split-and-order"
                "O(n²)", "O(n^2)" -> "pair-by-pair checks"
                "O(V+E)", "O(V + E)" -> "every road once"
                else -> "step-by-step"
            }
        }

        // 5. Symbolic comparison operators in prose -> natural English words (WP-101 / JC-65)
        text = splitCompareRegex.replace(text) { m ->
            "smaller than ${m.groupValues[1]} and ${m.groupValues[2]} or larger"
        }
        text = text.replace("<=", "at most")
        text = text.replace(">=", "at least")
        text = text.replace("!=", "not equal to")
        text = text.replace("==", "equals")

        // 6. Algorithm-contextual cleanup (Pivot -> Divider in QuickSort)
        if (algorithmId == AlgorithmId.QUICK_SORT) {
            text = text.replace("PIVOT", "DIVIDER")
            text = text.replace("Pivot", "Divider")
            text = text.replace("pivot", "Divider")
        }

        text = multiSpaceRegex.replace(text, " ")
        return ensureSentenceCapitalized(text)
    }

    /**
     * Produces a concise (`<= 24` chars), zero-jargon spatial callout pill label.
     */
    fun humanizeCalloutLabel(
        raw: String,
        algorithmId: AlgorithmId = AlgorithmId.TWO_POINTERS
    ): String {
        var label = raw
        label = gPlusHRegex.replace(label) { m ->
            "${m.groupValues[3]} (${m.groupValues[1]}+${m.groupValues[2]})"
        }
        label = bfNegativeRegex.replace(label) { m -> "${m.groupValues[1]} R tilt" }
        label = bfPositiveRegex.replace(label) { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 0
            if (n == 0) "Balanced" else "$n L tilt"
        }
        label = label.replace("ROT R", "Turn R").replace("ROT L", "Turn L")
        label = humanizeText(label, algorithmId)
        return if (label.length <= 24) label else label.take(23).trimEnd() + "…"
    }
}
