package com.promax.mode.data
import android.content.Context
import com.promax.mode.model.BoosterMode
import com.promax.mode.model.GameProfile
import org.json.JSONObject

class ProfileStore(context: Context) {
    private val profiles = context.getSharedPreferences("game_profiles", Context.MODE_PRIVATE)
    private val tracked = context.getSharedPreferences("tracked_games", Context.MODE_PRIVATE)
    fun getProfile(packageName: String): GameProfile {
        val raw = profiles.getString("profile:" + packageName, null) ?: return GameProfile()
        return try {
            val json = JSONObject(raw)
            GameProfile(
                mode = runCatching { BoosterMode.valueOf(json.optString("mode", "BALANCED")) }
                    .getOrDefault(BoosterMode.BALANCED),
                dndEnabled = json.optBoolean("dnd", false),
                brightness = json.optDouble("brightness", 0.75).toFloat().coerceIn(0.25f, 1f)
            )
        } catch (_: Exception) { GameProfile() }
    }
    fun saveProfile(packageName: String, profile: GameProfile) {
        val json = JSONObject().put("mode", profile.mode.name)
            .put("dnd", profile.dndEnabled).put("brightness", profile.brightness.toDouble())
        profiles.edit().putString("profile:" + packageName, json.toString()).apply()
    }
    fun isTracked(packageName: String): Boolean = tracked.getBoolean("game:" + packageName, false)
    fun setTracked(packageName: String, enabled: Boolean) {
        tracked.edit().putBoolean("game:" + packageName, enabled).apply()
    }
}
