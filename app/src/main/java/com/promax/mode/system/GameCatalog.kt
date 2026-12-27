package com.promax.mode.system
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.promax.mode.model.GameInfo

object GameCatalog {
    private val hints = listOf("game", "minecraft", "pubg", "bgmi", "freefire", "free fire",
        "codm", "callofduty", "roblox", "genshin", "asphalt", "clash", "mobilelegends",
        "standoff", "fortnite", "wildrift", "arena")
    @Suppress("DEPRECATION")
    fun load(context: Context): List<GameInfo> {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = if (Build.VERSION.SDK_INT >= 33)
            pm.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0L))
        else pm.queryIntentActivities(query, 0)
        return activities.mapNotNull { item ->
            val app = item.activityInfo?.applicationInfo ?: return@mapNotNull null
            if (app.packageName == context.packageName) return@mapNotNull null
            val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrDefault(app.packageName)
            val combined = (app.packageName + " " + label).lowercase()
            GameInfo(app.packageName, label,
                app.category == ApplicationInfo.CATEGORY_GAME || hints.any { combined.contains(it) })
        }.distinctBy { it.packageName }.sortedBy { it.displayName.lowercase() }
    }
}
