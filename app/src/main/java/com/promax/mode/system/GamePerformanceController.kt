package com.promax.mode.system

import android.content.Context
import android.os.Build
import android.os.PerformanceHintManager
import android.os.PowerManager
import android.os.Process
import java.io.Closeable
import java.util.concurrent.Executor

/**
 * Public Android performance hints and thermal observation.
 * This does not overclock hardware or bypass thermal protection.
 */
class GamePerformanceController(context: Context) : Closeable {
    private val appContext = context.applicationContext
    private val powerManager = appContext.getSystemService(PowerManager::class.java)
    private val hintManager: PerformanceHintManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(PerformanceHintManager::class.java)
        } else null

    private var hintSession: PerformanceHintManager.Session? = null
    private var thermalListener: PowerManager.OnThermalStatusChangedListener? = null

    val isPerformanceHintSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hintManager != null

    val thermalStatus: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { powerManager.currentThermalStatus }
                .getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        } else PowerManager.THERMAL_STATUS_NONE

    /** Call from the thread whose workload is being measured. */
    @Synchronized
    fun startHintSession(targetWorkDurationNanos: Long = 16_666_667L): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val manager = hintManager ?: return false
        closeHintSession()
        return runCatching {
            hintSession = manager.createHintSession(
                intArrayOf(Process.myTid()),
                targetWorkDurationNanos.coerceAtLeast(1L)
            )
            hintSession != null
        }.getOrDefault(false)
    }

    /** Report the measured work duration in nanoseconds. */
    @Synchronized
    fun reportActualWorkDuration(actualDurationNanos: Long): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val session = hintSession ?: return false
        return runCatching {
            session.reportActualWorkDuration(actualDurationNanos.coerceAtLeast(1L))
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun updateTargetWorkDuration(targetWorkDurationNanos: Long): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val session = hintSession ?: return false
        return runCatching {
            session.updateTargetWorkDuration(targetWorkDurationNanos.coerceAtLeast(1L))
            true
        }.getOrDefault(false)
    }

    /** Register Android thermal status callbacks on the supplied executor. */
    @Synchronized
    fun observeThermalStatus(executor: Executor, onChanged: (Int) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        removeThermalObserver()
        val listener = PowerManager.OnThermalStatusChangedListener { status -> onChanged(status) }
        val registered = runCatching {
            powerManager.addThermalStatusListener(executor, listener)
        }.isSuccess
        if (registered) thermalListener = listener
        return registered
    }

    @Synchronized
    fun removeThermalObserver() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val listener = thermalListener ?: return
        runCatching { powerManager.removeThermalStatusListener(listener) }
        thermalListener = null
    }

    @Synchronized
    private fun closeHintSession() {
        runCatching { hintSession?.close() }
        hintSession = null
    }

    @Synchronized
    override fun close() {
        removeThermalObserver()
        closeHintSession()
    }
}
