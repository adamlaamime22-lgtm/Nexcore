package com.example.engine

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.view.Display
import com.example.model.TelemetrySnapshot
import com.example.model.ThermalZoneInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class TelemetrySampler(
    private val context: Context,
    private val rootEngine: RootEngine
) {
    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val batteryManager =
        context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val displayManager =
        context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    suspend fun sample(
        thermalOverrideActive: Boolean,
        bypassChargingActive: Boolean
    ): TelemetrySnapshot = withContext(Dispatchers.IO) {
        // 1. RAM telemetry
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val freeMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val usedMb = (totalMb - freeMb).coerceAtLeast(0L)
        val ramPercent = ((usedMb.toDouble() / totalMb.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)

        // 2. Battery telemetry
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batteryTempDeci = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val batteryTempC = batteryTempDeci / 10f
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 3850) ?: 3850
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 50) ?: 50
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batteryPct = (level * 100) / scale
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val rawCurrent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = when {
            rawCurrent == Int.MIN_VALUE -> readSysBatteryCurrentMa()
            abs(rawCurrent) > 15_000 -> rawCurrent / 1000 // microamps -> milliamps
            else -> rawCurrent
        }
        val wattageW = abs((voltageMv / 1000f) * (currentMa / 1000f))

        // 3. Thermal zones & CPU temp
        val thermalZones = readThermalZones()
        val cpuTempC = pickCpuTempC(thermalZones, fallback = batteryTempC + 4.5f)

        // 4. CPU Clusters, GPU, IO, Swappiness
        val clusters = rootEngine.discoverCpuClusters()
        val gpu = rootEngine.detectGpu()
        val (_, ioSched, availIo) = rootEngine.discoverIoBlockInfo()
        val swappiness = rootEngine.readSwappiness()

        // 5. Display Refresh Rate
        val display: Display? = displayManager.getDisplay(Display.DEFAULT_DISPLAY)
        val currentHz = display?.mode?.refreshRate?.roundToInt() ?: 60
        val supportedHz = display?.supportedModes
            ?.map { it.refreshRate.roundToInt() }
            ?.distinct()
            ?.sorted()
            ?.takeIf { it.isNotEmpty() } ?: listOf(60)

        // 6. DND
        val dndActive = if (notificationManager.isNotificationPolicyAccessGranted) {
            notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            false
        }

        TelemetrySnapshot(
            cpuTempC = cpuTempC,
            batteryTempC = batteryTempC,
            batteryCurrentMa = currentMa,
            batteryVoltageMv = voltageMv,
            batteryWattageW = (wattageW * 10f).roundToInt() / 10f,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            ramUsedPercent = ramPercent,
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            ramFreeMb = freeMb,
            cpuClusters = clusters,
            gpuInfo = gpu,
            currentRefreshRateHz = currentHz,
            supportedRefreshRates = supportedHz,
            ioScheduler = ioSched,
            availableIoSchedulers = availIo,
            swappiness = swappiness,
            thermalZones = thermalZones,
            thermalOverrideActive = thermalOverrideActive,
            bypassChargingActive = bypassChargingActive,
            dndActive = dndActive,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun readSysBatteryCurrentMa(): Int {
        val candidates = listOf(
            "/sys/class/power_supply/battery/current_now",
            "/sys/class/power_supply/bms/current_now"
        )
        for (path in candidates) {
            try {
                val f = File(path)
                if (f.canRead()) {
                    val v = f.readText().trim().toIntOrNull() ?: continue
                    return if (abs(v) > 15_000) v / 1000 else v
                }
            } catch (_: Exception) {
            }
        }
        return 0
    }

    private fun readThermalZones(): List<ThermalZoneInfo> {
        val thermalDir = File("/sys/class/thermal")
        val zones = mutableListOf<ThermalZoneInfo>()
        val files = thermalDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("thermal_zone") }
            ?.sortedBy { it.name.removePrefix("thermal_zone").toIntOrNull() ?: 999 }
            ?: return zones

        for (zoneDir in files.take(36)) {
            try {
                val typeFile = File(zoneDir, "type")
                val tempFile = File(zoneDir, "temp")
                if (!tempFile.canRead()) continue
                val type = if (typeFile.canRead()) typeFile.readText().trim() else zoneDir.name
                val rawTemp = tempFile.readText().trim().toFloatOrNull() ?: continue
                val celsius = when {
                    rawTemp > 200f -> rawTemp / 1000f
                    rawTemp in -20f..150f -> rawTemp
                    else -> continue
                }
                if (celsius in 0f..130f) {
                    zones.add(ThermalZoneInfo(zoneDir.name, type, (celsius * 10f).roundToInt() / 10f))
                }
            } catch (_: Exception) {
            }
        }
        return zones
    }

    private fun pickCpuTempC(zones: List<ThermalZoneInfo>, fallback: Float): Float {
        if (zones.isEmpty()) return (fallback * 10f).roundToInt() / 10f
        val preferredKeywords = listOf("cpu", "soc", "tsens", "ap", "big", "prime", "cluster")
        val match = zones.firstOrNull { zone ->
            val lower = zone.type.lowercase()
            preferredKeywords.any { kw -> kw in lower }
        }
        return (match ?: zones.maxBy { it.tempCelsius }).tempCelsius
    }
}
