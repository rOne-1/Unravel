package com.unravel.core.database.repository

import androidx.datastore.core.DataStore
import com.unravel.core.database.model.ActiveSessionPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/**
 * Repository interface providing instant (< 1ms) in-memory session resume and asynchronous persistence.
 */
interface SessionRepository {
    /**
     * Hot reactive [StateFlow] emitting updates to the active session.
     */
    val activeSessionFlow: StateFlow<ActiveSessionPreferences>

    /**
     * Reads the current in-memory cached session instantly without blocking (< 1ms latency).
     */
    fun getActiveSession(): ActiveSessionPreferences

    /**
     * Persists the active session state into the underlying Proto DataStore.
     * Updates the in-memory [StateFlow] immediately and writes to DataStore asynchronously.
     */
    suspend fun saveActiveSession(session: ActiveSessionPreferences)

    /**
     * Clears the active session and resets it to the default empty state.
     */
    suspend fun clearSession()

    /**
     * Persists the active algorithm sub-variant ID (e.g., `bfs_wavefront`, `dfs_backtrack`, `astar_manhattan`).
     */
    suspend fun setSelectedVariantId(variantId: String) {
        saveActiveSession(getActiveSession().copy(selectedVariantId = variantId))
    }

    /**
     * Persists the user's preferred Live Code Trace language (`PLAIN_LOGIC` or `KOTLIN`).
     */
    suspend fun setCodeLanguageMode(mode: String) {
        saveActiveSession(getActiveSession().copy(codeLanguageMode = mode))
    }

    /**
     * Persists whether the user has completed the first-launch interactive onboarding sheet.
     */
    suspend fun setOnboardingCompleted(completed: Boolean = true) {
        saveActiveSession(getActiveSession().copy(hasCompletedOnboarding = completed))
    }

    /**
     * Persists whether Free Exploration mode (unlocking all 14 DAG nodes) is enabled.
     */
    suspend fun setFreeExplorationUnlocked(unlocked: Boolean) {
        saveActiveSession(getActiveSession().copy(freeExplorationUnlocked = unlocked))
    }

    /**
     * WP-94: Persists the learner's Explanation Style (`EVERYDAY` or `TECHNICAL_CODE`).
     */
    suspend fun setExperienceLens(lens: String) {
        saveActiveSession(getActiveSession().copy(experienceLens = lens))
    }

    /**
     * WP-94: Persists whether Calm Motion (reduced animation) is enabled.
     */
    suspend fun setCalmMotionEnabled(enabled: Boolean) {
        saveActiveSession(getActiveSession().copy(calmMotionEnabled = enabled))
    }

    /**
     * WP-94: Persists whether color-blind geometric symbol redundancy is enabled.
     */
    suspend fun setColorBlindSymbolsEnabled(enabled: Boolean) {
        saveActiveSession(getActiveSession().copy(colorBlindSymbolsEnabled = enabled))
    }

    /**
     * WP-94: Persists whether tactile haptic cues are enabled.
     */
    suspend fun setHapticsEnabled(enabled: Boolean) {
        saveActiveSession(getActiveSession().copy(hapticsEnabled = enabled))
    }
}

/**
 * Concrete implementation of [SessionRepository] powered by Proto DataStore with hot in-memory caching.
 */
class SessionRepositoryImpl(
    private val dataStore: DataStore<ActiveSessionPreferences>,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
) : SessionRepository {

    private val _activeSessionFlow = MutableStateFlow(ActiveSessionPreferences())
    override val activeSessionFlow: StateFlow<ActiveSessionPreferences> = _activeSessionFlow.asStateFlow()
    private val writeMutex = Mutex()
    private val pendingWrites = AtomicLong(0L)

    init {
        // Eagerly populate and sync in-memory StateFlow from persisted DataStore state
        // without clobbering newer in-memory writes that are still flushing to disk.
        scope.launch {
            dataStore.data.collect { persisted ->
                if (pendingWrites.get() == 0L) {
                    _activeSessionFlow.value = persisted
                }
            }
        }
    }

    override fun getActiveSession(): ActiveSessionPreferences {
        // Returns hot in-memory state in sub-millisecond latency (< 1ms)
        return _activeSessionFlow.value
    }

    override suspend fun saveActiveSession(session: ActiveSessionPreferences) {
        pendingWrites.incrementAndGet()
        // Update in-memory cache immediately
        _activeSessionFlow.value = session
        // Persist latest state to DataStore asynchronously in strict FIFO order
        scope.launch {
            try {
                writeMutex.withLock {
                    runCatching {
                        dataStore.updateData { _activeSessionFlow.value }
                    }
                }
            } finally {
                pendingWrites.decrementAndGet()
            }
        }
    }

    override suspend fun clearSession() {
        pendingWrites.incrementAndGet()
        val current = _activeSessionFlow.value
        val cleared = ActiveSessionPreferences(
            codeLanguageMode = current.codeLanguageMode,
            hasCompletedOnboarding = current.hasCompletedOnboarding,
            freeExplorationUnlocked = current.freeExplorationUnlocked,
            experienceLens = current.experienceLens,
            calmMotionEnabled = current.calmMotionEnabled,
            colorBlindSymbolsEnabled = current.colorBlindSymbolsEnabled,
            hapticsEnabled = current.hapticsEnabled
        )
        _activeSessionFlow.value = cleared
        scope.launch {
            try {
                writeMutex.withLock {
                    runCatching {
                        dataStore.updateData { _activeSessionFlow.value }
                    }
                }
            } finally {
                pendingWrites.decrementAndGet()
            }
        }
    }
}
