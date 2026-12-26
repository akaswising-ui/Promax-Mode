package com.promax.mode.domain.model

/**
 * Single lifecycle model shared by the game-session coordinator and UI.
 * PAUSED_OR_SWITCHED is deliberately distinct from EXITING_GAME so short app
 * switches and the lock screen do not immediately tear down a game session.
 */
enum class GameSessionPhase {
    IDLE,
    STARTING_GAME,
    IN_GAME,
    PAUSED_OR_SWITCHED,
    EXITING_GAME
}

data class GameSessionState(
    val phase: GameSessionPhase = GameSessionPhase.IDLE,
    val packageName: String? = null,
    val startedAtEpochMs: Long? = null,
    val lastTransitionAtEpochMs: Long = System.currentTimeMillis(),
    val message: String? = null
) {
    val hasActiveSession: Boolean
        get() = phase != GameSessionPhase.IDLE && packageName != null
}
