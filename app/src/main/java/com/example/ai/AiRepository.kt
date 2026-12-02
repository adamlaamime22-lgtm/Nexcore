package com.example.ai

import com.example.model.AiAdviceReport
import com.example.model.GameAppConfig
import com.example.model.PerformanceProfile
import com.example.model.PrivilegeState
import com.example.model.TelemetrySnapshot
import kotlinx.coroutines.delay

interface AiRepository {
    suspend fun analyzeSetup(
        query: String,
        telemetry: TelemetrySnapshot,
        privilegeState: PrivilegeState,
        selectedGame: GameAppConfig?
    ): AiAdviceReport
}

/**
 * Placeholder implementation used when Firebase setup was declined.
 * Provides clearly labeled sample tuning guidance derived locally from current telemetry
 * without making direct Gemini REST calls or embedding any API key.
 */
class PlaceholderAiRepository : AiRepository {
    override suspend fun analyzeSetup(
        query: String,
        telemetry: TelemetrySnapshot,
        privilegeState: PrivilegeState,
        selectedGame: GameAppConfig?
    ): AiAdviceReport {
        delay(350L)

        val gameTitle = selectedGame?.appName ?: "Global Gaming Profile"
        val hotDevice = telemetry.cpuTempC >= 43f || telemetry.batteryTempC >= 41f
        val maxHz = telemetry.supportedRefreshRates.maxOrNull() ?: 60

        val recommendedProfile = when {
            hotDevice -> PerformanceProfile.HIGH
            query.contains("max", ignoreCase = true) || query.contains("fps", ignoreCase = true) ->
                PerformanceProfile.MAX
            else -> PerformanceProfile.HIGH
        }

        val recommendedFps = when (recommendedProfile) {
            PerformanceProfile.MAX -> minOf(120, maxHz).coerceAtLeast(60)
            PerformanceProfile.HIGH -> minOf(90, maxHz).coerceAtLeast(60)
            PerformanceProfile.AUTO -> 60
        }

        val steps = buildList {
            add("[Sample Placeholder Response] Target $gameTitle with ${recommendedProfile.label} profile @ ${recommendedFps} FPS.")
            if (privilegeState.rootGranted) {
                add("Root Kernel: Set CPU clusters to performance/schedutil, drop VM caches, and tune vm.swappiness=20.")
            } else {
                add("Root unavailable: Kernel CPU/GPU sysfs overrides are skipped; grant su for direct clock locks.")
            }
            if (privilegeState.shizukuGranted) {
                add("Shizuku Binder: Apply 'cmd game mode performance' and lock refresh rate to ${recommendedFps}Hz.")
            } else {
                add("Shizuku inactive: Enable Shizuku or rely on Root fallback for framework Game Mode and wm scaling.")
            }
            if (telemetry.ramUsedPercent >= 70) {
                add("RAM Pressure (${telemetry.ramUsedPercent}%): Run Boost & Launch to force-stop non-whitelisted apps before launch.")
            }
        }

        val thermalNote = if (hotDevice) {
            "Thermal Alert: CPU is ${telemetry.cpuTempC}°C — keep Thermal Override OFF to avoid triggering the 50°C auto-restore guard."
        } else {
            "Thermal Headroom OK: CPU ${telemetry.cpuTempC}°C / Battery ${telemetry.batteryTempC}°C. 50°C safety guard remains armed."
        }

        return AiAdviceReport(
            headline = "Sample Tuning Brief for $gameTitle",
            recommendedProfile = recommendedProfile,
            recommendedFps = recommendedFps,
            recommendedRefreshHz = recommendedFps,
            tuningSteps = steps,
            thermalNote = thermalNote,
            isPlaceholder = true
        )
    }
}
