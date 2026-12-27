package com.promax.mode.model
enum class BoosterMode { PERFORMANCE, BALANCED, BATTERY_SAVER }
data class GameProfile(
    val mode: BoosterMode = BoosterMode.BALANCED,
    val dndEnabled: Boolean = false,
    val brightness: Float = 0.75f
) {
    val hudIntervalMs: Long
        get() = when (mode) {
            BoosterMode.PERFORMANCE -> 1000L
            BoosterMode.BALANCED -> 2000L
            BoosterMode.BATTERY_SAVER -> 5000L
        }
}
