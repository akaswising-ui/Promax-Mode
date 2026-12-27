package com.promax.mode.data

import com.promax.mode.model.BoosterMode
import com.promax.mode.model.GameProfile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class GameSpaceRepository @Inject constructor(
    private val dao: GameSpaceDao,
    private val settingsStore: GlobalSettingsStore
) {
    val settings = settingsStore.settings

    fun observeProfiles(): Flow<Map<String, GameProfile>> =
        dao.observeProfiles().map { rows ->
            rows.associate { row ->
                row.packageName to GameProfile(
                    mode = runCatching { BoosterMode.valueOf(row.mode) }
                        .getOrDefault(BoosterMode.BALANCED),
                    dndEnabled = row.dndEnabled,
                    brightness = row.brightness.coerceIn(0.25f, 1f)
                )
            }
        }

    fun observeRecentSessions(limit: Int = 10): Flow<List<GameSessionEntity>> =
        dao.observeRecentSessions(limit.coerceIn(1, 50))

    suspend fun saveProfile(packageName: String, profile: GameProfile) {
        dao.upsertProfile(
            GameProfileEntity(
                packageName = packageName,
                mode = profile.mode.name,
                dndEnabled = profile.dndEnabled,
                brightness = profile.brightness.coerceIn(0.25f, 1f),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun setOverlayEnabled(enabled: Boolean) =
        settingsStore.setOverlayEnabled(enabled)

    suspend fun setDefaultMode(mode: BoosterMode) =
        settingsStore.setDefaultMode(mode)

    suspend fun setTelemetryInterval(intervalMs: Long) =
        settingsStore.setTelemetryInterval(intervalMs)
}
