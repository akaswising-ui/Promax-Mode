package com.promax.mode.system
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.SystemClock
import java.net.InetSocketAddress
import java.net.Socket

data class DeviceSnapshot(
    val usedRamMb: Long, val totalRamMb: Long, val batteryPercent: Int,
    val batteryTemperatureC: Float?, val charging: Boolean, val network: String
)
object TelemetryReader {
    fun read(context: Context): DeviceSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memory)
        val total = memory.totalMem / (1024L * 1024L)
        val available = memory.availMem / (1024L * 1024L)
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val rawTemp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val temp = if (rawTemp >= 0) rawTemp / 10f else null
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = if (network != null) cm.getNetworkCapabilities(network) else null
        val name = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        return DeviceSnapshot((total - available).coerceAtLeast(0L), total, percent, temp, charging, name)
    }
    fun measureTcpLatencyMs(): Long? {
        val socket = Socket()
        return try {
            val start = SystemClock.elapsedRealtime()
            socket.connect(InetSocketAddress("1.1.1.1", 443), 1200)
            SystemClock.elapsedRealtime() - start
        } catch (_: Exception) { null }
        finally { runCatching { socket.close() } }
    }
}
