package com.promax.mode.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.promax.mode.model.BoosterMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.gameSpacePreferences by preferencesDataStore(name = "game_space_settings")

data class GlobalGameSettings(
    val overlayEnabled: Boolean = true,
    val defaultMode: BoosterMode = BoosterMode.BALANCED,
    val telemetryIntervalMs: Long = 2000L
)

@Singleton
class GlobalSettingsStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val store: DataStore<Preferences> = context.gameSpacePreferences

    val settings: Flow<GlobalGameSettings> = store.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences ->
            val modeName = preferences[stringPreferencesKey(KEY_DEFAULT_MODE)]
                ?: BoosterMode.BALANCED.name
            val mode = runCatching { BoosterMode.valueOf(modeName) }
                .getOrDefault(BoosterMode.BALANCED)

            GlobalGameSettings(
                overlayEnabled = preferences[booleanPreferencesKey(KEY_OVERLAY_ENABLED)] ?: true,
                defaultMode = mode,
                telemetryIntervalMs = (preferences[longPreferencesKey(KEY_TELEMETRY_INTERVAL)] ?: 2000L)
                    .coerceIn(1000L, 10000L)
            )
        }

    suspend fun setOverlayEnabled(enabled: Boolean) {
        store.edit { it[booleanPreferencesKey(KEY_OVERLAY_ENABLED)] = enabled }
    }

    suspend fun setDefaultMode(mode: BoosterMode) {
        store.edit { it[stringPreferencesKey(KEY_DEFAULT_MODE)] = mode.name }
    }

    suspend fun setTelemetryInterval(intervalMs: Long) {
        store.edit {
            it[longPreferencesKey(KEY_TELEMETRY_INTERVAL)] =
                intervalMs.coerceIn(1000L, 10000L)
        }
    }

    private companion object {
        const val KEY_OVERLAY_ENABLED = "overlay_enabled"
        const val KEY_DEFAULT_MODE = "default_mode"
        const val KEY_TELEMETRY_INTERVAL = "telemetry_interval_ms"
    }
}
