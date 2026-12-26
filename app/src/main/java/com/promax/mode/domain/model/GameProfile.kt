package com.promax.mode.domain.model

/** Per-game preferences. Optional system features remain opt-in. */
data class GameProfile(
    val packageName: String,
    val dndEnabled: Boolean = false,
    val notificationFilteringEnabled: Boolean = false,
    val floatingPanelEnabled: Boolean = true,
    val monitoringIntervalMs: Long = 2_000L,
    val favorite: Boolean = false,
    val lastPlayedAtEpochMs: Long = 0L,
    val totalPlayTimeMs: Long = 0L
) {
    init {
        require(packageName.isNotBlank())
        require(monitoringIntervalMs in 1_000L..10_000L)
        require(totalPlayTimeMs >= 0L)
    }
}
