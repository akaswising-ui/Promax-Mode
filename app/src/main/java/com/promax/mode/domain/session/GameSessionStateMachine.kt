package com.promax.mode.domain.session

import com.promax.mode.domain.model.GameSessionPhase
import com.promax.mode.domain.model.GameSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Thread-safe single source of truth for the session lifecycle.
 * Invalid transitions are rejected rather than silently corrupting state.
 */
class GameSessionStateMachine(
    initial: GameSessionState = GameSessionState()
) {
    private val lock = Any()
    private val mutableState = MutableStateFlow(initial)
    val state: StateFlow<GameSessionState> = mutableState.asStateFlow()

    fun begin(packageName: String, now: Long = System.currentTimeMillis()): Boolean {
        if (packageName.isBlank()) return false
        synchronized(lock) {
            val current = mutableState.value
            if (current.phase != GameSessionPhase.IDLE &&
                current.phase != GameSessionPhase.EXITING_GAME
            ) return false
            mutableState.value = GameSessionState(
                phase = GameSessionPhase.STARTING_GAME,
                packageName = packageName,
                startedAtEpochMs = now,
                lastTransitionAtEpochMs = now
            )
            return true
        }
    }

    fun markInGame(now: Long = System.currentTimeMillis()): Boolean =
        transition(GameSessionPhase.STARTING_GAME, GameSessionPhase.IN_GAME, now)

    fun pauseOrSwitch(now: Long = System.currentTimeMillis()): Boolean =
        transition(GameSessionPhase.IN_GAME, GameSessionPhase.PAUSED_OR_SWITCHED, now)

    fun resume(now: Long = System.currentTimeMillis()): Boolean =
        transition(GameSessionPhase.PAUSED_OR_SWITCHED, GameSessionPhase.IN_GAME, now)

    fun beginExit(reason: String? = null, now: Long = System.currentTimeMillis()): Boolean {
        synchronized(lock) {
            val current = mutableState.value
            if (current.phase == GameSessionPhase.IDLE ||
                current.phase == GameSessionPhase.EXITING_GAME
            ) return false
            mutableState.value = current.copy(
                phase = GameSessionPhase.EXITING_GAME,
                lastTransitionAtEpochMs = now,
                message = reason
            )
            return true
        }
    }

    /** Called only after system state restoration and overlay cleanup complete. */
    fun finishExit(now: Long = System.currentTimeMillis()): Boolean =
        transition(GameSessionPhase.EXITING_GAME, GameSessionPhase.IDLE, now, clearSession = true)

    private fun transition(
        expected: GameSessionPhase,
        next: GameSessionPhase,
        now: Long,
        clearSession: Boolean = false
    ): Boolean {
        synchronized(lock) {
            val current = mutableState.value
            if (current.phase != expected) return false
            mutableState.value = if (clearSession) {
                GameSessionState(lastTransitionAtEpochMs = now)
            } else {
                current.copy(phase = next, lastTransitionAtEpochMs = now)
            }
            return true
        }
    }
}
