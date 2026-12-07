package com.unravel.core.database.model

import kotlinx.serialization.Serializable

/**
 * Persisted state of the active learning session and V2 learnability preferences.
 * All V2 fields carry safe defaults so legacy v0.6.0-beta.0 `active_session.pb` payloads
 * deserialize cleanly with zero data loss (WP-69 / JC-48 / Guardrail 6).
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
    val freeExplorationUnlocked: Boolean = false
)
