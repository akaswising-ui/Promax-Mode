package com.promax.mode.system

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.promax.mode.data.GameSpaceDatabase

class SessionMaintenanceWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val cutoff = System.currentTimeMillis() - RETENTION_DAYS * MILLIS_PER_DAY
            GameSpaceDatabase.getInstance(applicationContext)
                .gameSpaceDao()
                .deleteSessionsBefore(cutoff)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "game-space-session-maintenance"
        private const val RETENTION_DAYS = 60L
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    }
}
