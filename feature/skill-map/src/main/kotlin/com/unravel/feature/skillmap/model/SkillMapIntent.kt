package com.unravel.feature.skillmap.model

/**
 * User and system intents consumed by [com.unravel.feature.skillmap.SkillMapViewModel].
 */
sealed interface SkillMapIntent {
    /** Selects a specific skill node to show inspection telemetry / actions. */
    data class SelectNode(val nodeId: String) : SkillMapIntent

    /** Clears the current node selection. */
    data object ClearSelection : SkillMapIntent

    /** Refreshes graph nodes and prerequisite resolutions from Room. */
    data object RefreshGraph : SkillMapIntent

    /** Updates the mastery state of a node (e.g. marking as MASTERED or TINKERED). */
    data class UpdateMasteryState(val nodeId: String, val masteryState: String) : SkillMapIntent

    /** Clears active session in SessionRepository, dismissing Jump Back In banner. */
    data object ClearActiveSession : SkillMapIntent

    /** Explicitly shows or hides the 3-slide First-Launch Onboarding sheet (WP-77). */
    data class ShowOnboarding(val visible: Boolean) : SkillMapIntent

    /** Completes onboarding and optionally enables Free Exploration across all 14 nodes (WP-77). */
    data class CompleteOnboarding(val unlockAllNodes: Boolean = false) : SkillMapIntent

    /** Toggles global Free Exploration unlock across all 14 curriculum nodes (WP-78 / JC-49). */
    data class ToggleFreeExploration(val enabled: Boolean) : SkillMapIntent

    /** Dismisses the floating locked-node prerequisite toast (WP-78). */
    data object DismissLockedNodeToast : SkillMapIntent
}
