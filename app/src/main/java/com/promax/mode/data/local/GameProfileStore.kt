package com.promax.mode.data.local

import android.content.Context
import com.promax.mode.domain.model.GameProfile
import org.json.JSONObject

/**
 * Lightweight first migration step for per-game profiles.
 * Uses a single atomic SharedPreferences JSON document so existing installs
 * need no database migration. This can later be replaced behind this API by Room.
 */
class GameProfileStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "promax_game_profiles_v1",
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun get(packageName: String): GameProfile? {
        if (packageName.isBlank()) return null
        val raw = preferences.getString(packageName, null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            GameProfile(
                packageName = packageName,
                dndEnabled = json.optBoolean("dndEnabled", false),
                notificationFilteringEnabled = json.optBoolean("notificationFilteringEnabled", false),
                floatingPanelEnabled = json.optBoolean("floatingPanelEnabled", true),
                monitoringIntervalMs = json.optLong("monitoringIntervalMs", 2_000L).coerceIn(1_000L, 10_000L),
                favorite = json.optBoolean("favorite", false),
                lastPlayedAtEpochMs = json.optLong("lastPlayedAtEpochMs", 0L).coerceAtLeast(0L),
                totalPlayTimeMs = json.optLong("totalPlayTimeMs", 0L).coerceAtLeast(0L)
            )
        }.getOrNull()
    }

    @Synchronized
    fun save(profile: GameProfile): Boolean {
        val json = JSONObject()
            .put("dndEnabled", profile.dndEnabled)
            .put("notificationFilteringEnabled", profile.notificationFilteringEnabled)
            .put("floatingPanelEnabled", profile.floatingPanelEnabled)
            .put("monitoringIntervalMs", profile.monitoringIntervalMs)
            .put("favorite", profile.favorite)
            .put("lastPlayedAtEpochMs", profile.lastPlayedAtEpochMs)
            .put("totalPlayTimeMs", profile.totalPlayTimeMs)
        return preferences.edit().putString(profile.packageName, json.toString()).commit()
    }

    @Synchronized
    fun all(): List<GameProfile> = preferences.all.keys.mapNotNull(::get)
        .sortedWith(compareByDescending<GameProfile> { it.favorite }.thenBy { it.packageName })
}
