package com.promax.mode.data

import android.content.Context
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object SessionTracker {
    private const val PREFS = "game_space_active_session"
    private const val KEY_ID = "id"
    private const val KEY_PACKAGE = "package"
    private const val KEY_STARTED = "started"
    private const val KEY_MODE = "mode"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var pendingWrite: Job? = null

    @Synchronized
    fun begin(context: Context, packageName: String, mode: String): String {
        val appContext = context.applicationContext
        val id = UUID.randomUUID().toString()
        val startedAt = System.currentTimeMillis()

        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ID, id)
            .putString(KEY_PACKAGE, packageName)
            .putLong(KEY_STARTED, startedAt)
            .putString(KEY_MODE, mode)
            .apply()

        pendingWrite = ioScope.launch {
            GameSpaceDatabase.getInstance(appContext).gameSpaceDao().insertSession(
                GameSessionEntity(
                    id = id,
                    packageName = packageName,
                    startedAt = startedAt,
                    endedAt = null,
                    durationMs = 0L,
                    mode = mode,
                    usedTools = ""
                )
            )
        }
        return id
    }

    @Synchronized
    fun finish(context: Context, usedTools: String) {
        val appContext = context.applicationContext
        val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = preferences.getString(KEY_ID, null) ?: return
        val packageName = preferences.getString(KEY_PACKAGE, "").orEmpty()
        val startedAt = preferences.getLong(KEY_STARTED, System.currentTimeMillis())
        val mode = preferences.getString(KEY_MODE, "BALANCED").orEmpty()
        val endedAt = System.currentTimeMillis()

        preferences.edit().clear().apply()

        val previousWrite = pendingWrite
        pendingWrite = ioScope.launch {
            previousWrite?.join()
            val dao = GameSpaceDatabase.getInstance(appContext).gameSpaceDao()
            if (dao.findSession(id) == null) {
                dao.insertSession(
                    GameSessionEntity(
                        id = id,
                        packageName = packageName,
                        startedAt = startedAt,
                        endedAt = null,
                        durationMs = 0L,
                        mode = mode,
                        usedTools = ""
                    )
                )
            }
            dao.completeSession(
                id = id,
                endedAt = endedAt,
                durationMs = (endedAt - startedAt).coerceAtLeast(0L),
                usedTools = usedTools
            )
        }
    }
}
