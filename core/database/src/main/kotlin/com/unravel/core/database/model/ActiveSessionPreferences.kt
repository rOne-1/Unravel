package com.unravel.core.database.model

import kotlinx.serialization.Serializable

/**
 * Persisted state of the active learning session, V2 learnability preferences,
 * and V3 human-first lens & universal accessibility preferences.
 * All V2/V3 fields carry safe defaults so legacy v0.6.0-beta.0 and v0.8.0-beta.2
 * `active_session.pb` payloads deserialize cleanly with zero data loss (WP-69 / WP-94 / Guardrail 6).
 */
@Serializable
data class ActiveSessionPreferences(
    val algorithmId: String = "",
    val stepIndex: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val datasetJson: String = "",
    val timestampEpochMs: Long = 0L,
    val selectedVariantId: String = "",
    val codeLanguageMode: String = "PLAIN_LOGIC",
    val hasCompletedOnboarding: Boolean = false,
    val freeExplorationUnlocked: Boolean = false,
    val experienceLens: String = "EVERYDAY",
    val calmMotionEnabled: Boolean = false,
    val colorBlindSymbolsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true
)
