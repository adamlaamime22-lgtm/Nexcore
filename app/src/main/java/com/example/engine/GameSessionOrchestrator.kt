package com.example.engine

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.example.data.GameConfigRepository
import com.example.model.ActiveSessionState
import com.example.model.DeepScanReport
import com.example.model.GameAppConfig
import com.example.model.HardwareBaselineSnapshot
import com.example.model.PerformanceProfile
import com.example.model.TelemetrySnapshot
import com.example.service.FloatingHudService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class GameSessionOrchestrator(
    private val context: Context,
    val coordinator: HybridPrivilegeCoordinator,
    val telemetrySampler: TelemetrySampler,
    val repository: GameConfigRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val _telemetry = MutableStateFlow(TelemetrySnapshot())
    val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()

    private val _sessionState = MutableStateFlow(ActiveSessionState())
    val sessionState: StateFlow<ActiveSessionState> = _sessionState.asStateFlow()

    private var baselineSnapshot: HardwareBaselineSnapshot? = null
    private var refreshRateBaseline: Pair<String, String>? = null
    private var telemetryLoopJob: Job? = null
    private var thermalOverrideActive = false
    private var bypassChargingActive = false

    fun startTelemetryAndWatchdog() {
        if (telemetryLoopJob?.isActive == true) return
        telemetryLoopJob = scope.launch {
            while (isActive) {
                try {
                    val snap = telemetrySampler.sample(
                        thermalOverrideActive = thermalOverrideActive,
                        bypassChargingActive = bypassChargingActive
                    )
                    _telemetry.value = snap

                    // 50C Thermal Auto-Restore Safety Guard
                    if ((thermalOverrideActive || bypassChargingActive) &&
                        (snap.cpuTempC >= THERMAL_AUTO_RESTORE_C || snap.batteryTempC >= THERMAL_AUTO_RESTORE_C)
                    ) {
                        Log.w(
                            TAG,
                            "50C Thermal Watchdog triggered! CPU=${snap.cpuTempC}C BAT=${snap.batteryTempC}C"
                        )
                        restoreThermalAndChargingSafety()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Telemetry loop sample error", e)
                }
                delay(1000L)
            }
        }
    }

    private suspend fun restoreThermalAndChargingSafety() {
        if (thermalOverrideActive) {
            coordinator.rootEngine.setThermalOverride(false, baselineSnapshot)
            thermalOverrideActive = false
        }
        if (bypassChargingActive) {
            coordinator.rootEngine.setBypassCharging(false, baselineSnapshot)
            bypassChargingActive = false
        }
        _sessionState.value = _sessionState.value.copy(
            thermalOverrideActive = false,
            bypassChargingActive = false,
            thermalWatchdogTripped = true,
            lastBoostSummary = "50°C Thermal Guard tripped — stock thermals & charging restored"
        )
    }

    suspend fun ensureBaselineCaptured() {
        if (baselineSnapshot == null) {
            baselineSnapshot = coordinator.rootEngine.captureBaselineSnapshot()
        }
        if (refreshRateBaseline == null) {
            refreshRateBaseline = coordinator.readRefreshRateBaseline()
        }
    }

    suspend fun applyGlobalProfile(profile: PerformanceProfile): String {
        ensureBaselineCaptured()
        repository.setGlobalProfile(profile)
        val results = coordinator.applyKernelProfile(profile, baselineSnapshot)
        val activeGame = _sessionState.value.activeGamePackage
        if (!activeGame.isNullOrBlank()) {
            coordinator.setGameMode(activeGame, profile, profile.defaultTargetFps)
        }
        val summary = buildSummary("Profile -> ${profile.label}", results)
        _sessionState.value = _sessionState.value.copy(
            activeProfile = profile,
            targetFps = profile.defaultTargetFps,
            lastBoostSummary = summary
        )
        return summary
    }

    suspend fun setThermalOverride(enable: Boolean): String {
        ensureBaselineCaptured()
        if (enable) {
            val snap = _telemetry.value
            if (snap.cpuTempC >= THERMAL_AUTO_RESTORE_C || snap.batteryTempC >= THERMAL_AUTO_RESTORE_C) {
                return "Blocked: Device already at ${snap.cpuTempC}°C (>= 50°C safety threshold)"
            }
        }
        val res = coordinator.rootEngine.setThermalOverride(enable, baselineSnapshot)
        thermalOverrideActive = enable && res.success
        _sessionState.value = _sessionState.value.copy(
            thermalOverrideActive = thermalOverrideActive,
            thermalWatchdogTripped = false,
            lastBoostSummary = if (enable) {
                if (res.success) "Thermal Override ACTIVE (50°C auto-restore armed)"
                else res.output
            } else {
                "Stock thermal policy restored"
            }
        )
        return _sessionState.value.lastBoostSummary
    }

    suspend fun setBypassCharging(enable: Boolean): String {
        ensureBaselineCaptured()
        val res = coordinator.rootEngine.setBypassCharging(enable, baselineSnapshot)
        bypassChargingActive = enable && res.success
        _sessionState.value = _sessionState.value.copy(
            bypassChargingActive = bypassChargingActive,
            lastBoostSummary = if (enable) {
                if (res.success) "Bypass / Direct Power flag applied (50°C auto-restore armed)"
                else res.output
            } else {
                "Normal battery charging restored"
            }
        )
        return _sessionState.value.lastBoostSummary
    }

    fun setDndEnabled(enable: Boolean): Boolean {
        if (!notificationManager.isNotificationPolicyAccessGranted) return false
        notificationManager.setInterruptionFilter(
            if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        _sessionState.value = _sessionState.value.copy(
            dndActive = enable,
            lastBoostSummary = if (enable) "Gaming DND Priority Mode ON" else "Gaming DND OFF"
        )
        return true
    }

    suspend fun flushRamAndBackgroundApps(
        alsoSuspendMarked: Boolean = false,
        activeGamePackage: String? = _sessionState.value.activeGamePackage
    ): Pair<Int, String> {
        val apps = repository.scanUserAppsForWhitelist(activeGamePackage)
        val nonWhitelisted = apps.filter { !it.isWhitelisted }
        val toStop = nonWhitelisted.filter { !alsoSuspendMarked || !it.suspendInsteadOfStop }.map { it.packageName }
        val toSuspend = if (alsoSuspendMarked) {
            nonWhitelisted.filter { it.suspendInsteadOfStop }.map { it.packageName }
        } else {
            emptyList()
        }

        val estimatedReclaimed = nonWhitelisted.filter { it.isRunning }.sumOf { it.estimatedRamMb.coerceAtLeast(32) }
        val stopRes = coordinator.forceStopPackages(toStop)
        val suspendRes = if (toSuspend.isNotEmpty()) {
            coordinator.suspendPackages(toSuspend, suspend = true)
        } else {
            CommandExecutionResult(true, "", "NONE")
        }
        val vmRes = coordinator.rootEngine.flushDropCachesAndTuneVm(
            swappiness = when (_sessionState.value.activeProfile) {
                PerformanceProfile.MAX -> 10
                PerformanceProfile.HIGH -> 25
                PerformanceProfile.AUTO -> 45
            }
        )

        val currentSuspended = (_sessionState.value.suspendedPackages + toSuspend).distinct()
        val msg = "Flushed ${toStop.size} apps" +
            (if (toSuspend.isNotEmpty()) ", suspended ${toSuspend.size}" else "") +
            (if (vmRes.success) ", VM caches dropped" else "") +
            " (~${estimatedReclaimed} MB freed)"

        _sessionState.value = _sessionState.value.copy(
            reclaimedRamMb = estimatedReclaimed,
            suspendedPackages = currentSuspended,
            lastBoostSummary = msg
        )
        return estimatedReclaimed to msg
    }

    suspend fun boostAndLaunchGame(config: GameAppConfig): Pair<Boolean, String> {
        ensureBaselineCaptured()
        repository.saveGameConfig(config.copy(lastPlayedMs = System.currentTimeMillis()))

        // 1. Background App Cleanup (force-stop + optional pm suspend)
        val (_, ramMsg) = flushRamAndBackgroundApps(
            alsoSuspendMarked = config.suspendNonWhitelisted,
            activeGamePackage = config.packageName
        )

        // 2. Kernel Profile
        val kernelResults = coordinator.applyKernelProfile(config.profile, baselineSnapshot)

        // 3. Framework Game Mode & FPS
        val gameModeRes = coordinator.setGameMode(config.packageName, config.profile, config.targetFps)

        // 4. Display Refresh Rate & Resolution Scale
        val hzRes = coordinator.setRefreshRate(config.targetRefreshHz)
        val resScaleRes = if (config.resolutionScalePercent < 100) {
            coordinator.setResolutionScale(config.resolutionScalePercent)
        } else {
            CommandExecutionResult(true, "Native resolution", "NONE")
        }

        // 5. DND & Optional Thermal / Bypass Charging
        if (config.enableDnd) setDndEnabled(true)
        if (config.enableThermalOverride) setThermalOverride(true)
        if (config.enableBypassCharging) setBypassCharging(true)

        // 6. Start Floating HUD overlay if permission granted and setting enabled
        val autoHud = repository.autoHudOnLaunchFlow.first()
        if (autoHud && Settings.canDrawOverlays(context)) {
            startFloatingHud()
        }

        val summary = buildString {
            append("${config.appName} [${config.profile.label}]")
            if (gameModeRes.success) append(" • GameMode@${config.targetFps}fps")
            if (hzRes.success) append(" • ${config.targetRefreshHz}Hz")
            if (resScaleRes.success && config.resolutionScalePercent < 100) {
                append(" • ${config.resolutionScalePercent}% Res")
            }
            if (kernelResults.any { it.success }) append(" • Kernel Locked")
            append(" • $ramMsg")
        }

        _sessionState.value = _sessionState.value.copy(
            activeGamePackage = config.packageName,
            activeGameName = config.appName,
            activeProfile = config.profile,
            targetFps = config.targetFps,
            targetRefreshHz = config.targetRefreshHz,
            resolutionScalePercent = config.resolutionScalePercent,
            lastBoostSummary = summary
        )

        // 7. Launch game activity
        val launchIntent = context.packageManager.getLaunchIntentForPackage(config.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (launchIntent != null) {
            context.startActivity(launchIntent)
            true to summary
        } else {
            false to "Boost applied, but no launchable Activity found for ${config.packageName}"
        }
    }

    suspend fun endGameSessionAndRestore(): String {
        val state = _sessionState.value
        val activePkg = state.activeGamePackage

        // Restore kernel defaults
        coordinator.applyKernelProfile(PerformanceProfile.AUTO, baselineSnapshot)
        if (thermalOverrideActive) coordinator.rootEngine.setThermalOverride(false, baselineSnapshot)
        if (bypassChargingActive) coordinator.rootEngine.setBypassCharging(false, baselineSnapshot)
        thermalOverrideActive = false
        bypassChargingActive = false

        // Restore framework defaults
        if (!activePkg.isNullOrBlank()) {
            coordinator.setGameMode(activePkg, PerformanceProfile.AUTO, 60)
        }
        refreshRateBaseline?.let { (minR, peakR) ->
            coordinator.restoreRefreshRate(minR, peakR)
        }
        if (state.resolutionScalePercent < 100) {
            coordinator.setResolutionScale(100)
        }
        if (state.suspendedPackages.isNotEmpty()) {
            coordinator.suspendPackages(state.suspendedPackages, suspend = false)
        }
        if (state.dndActive) {
            setDndEnabled(false)
        }

        baselineSnapshot = null
        refreshRateBaseline = null

        _sessionState.value = ActiveSessionState(
            lastBoostSummary = "Session ended — stock clocks, thermals, display & apps restored"
        )
        return _sessionState.value.lastBoostSummary
    }

    suspend fun runQuickDeepScan(): DeepScanReport {
        val games = repository.scanInstalledGames()
        val snap = telemetrySampler.sample(thermalOverrideActive, bypassChargingActive)
        val priv = coordinator.privilegeState.value
        val hottest = snap.thermalZones.maxByOrNull { it.tempCelsius }
        val notes = mutableListOf<String>()

        if (!priv.rootGranted) {
            notes.add("Root (su) not granted — CPU/GPU/Thermal/VM sysfs writes will stay read-only.")
        } else {
            notes.add("Root kernel access active across ${snap.cpuClusters.size} CPU cluster(s).")
        }
        if (!priv.shizukuGranted) {
            notes.add("Shizuku Binder inactive — framework commands route via Root fallback if available.")
        } else {
            notes.add("Shizuku Binder IPC active for cmd game, refresh rate, wm scaling & pm suspend.")
        }
        if (snap.gpuInfo.basePath.isNotBlank()) {
            notes.add("GPU node detected: ${snap.gpuInfo.vendor.displayName} (${snap.gpuInfo.basePath}).")
        } else {
            notes.add("No direct kgsl/mali sysfs node readable without elevated vendor permissions.")
        }
        if (snap.ioScheduler != "unknown") {
            notes.add("Active I/O scheduler: ${snap.ioScheduler} (available: ${snap.availableIoSchedulers.joinToString(", ")}).")
        }

        return DeepScanReport(
            scannedAtMs = System.currentTimeMillis(),
            isScanning = false,
            installedGamesCount = games.size,
            installedGameNames = games.map { it.appName },
            thermalZonesCount = snap.thermalZones.size,
            hottestZoneLabel = hottest?.let { "${it.type} (${it.zoneName})" } ?: "Battery Sensor",
            hottestZoneTempC = hottest?.tempCelsius ?: snap.batteryTempC,
            cpuClusterSummary = snap.cpuClusters.map {
                "${it.label}: ${it.currentMhz}/${it.maxMhz} MHz [${it.governor}]"
            },
            gpuSummary = if (snap.gpuInfo.basePath.isNotBlank()) {
                "${snap.gpuInfo.vendor.displayName} @ ${snap.gpuInfo.currentFreqMhz}/${snap.gpuInfo.maxFreqMhz} MHz (${snap.gpuInfo.governor})"
            } else {
                "Standard Graphics Driver (Read-Only)"
            },
            ioSummary = "${snap.ioScheduler} • vm.swappiness=${snap.swappiness}",
            privilegeSummary = priv.hybridMode.label,
            diagnosticNotes = notes
        )
    }

    fun startFloatingHud() {
        val intent = Intent(context, FloatingHudService::class.java).apply {
            action = FloatingHudService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun stopFloatingHud() {
        val intent = Intent(context, FloatingHudService::class.java).apply {
            action = FloatingHudService.ACTION_STOP
        }
        context.startService(intent)
    }

    private fun buildSummary(prefix: String, results: List<CommandExecutionResult>): String {
        val okCount = results.count { it.success }
        return "$prefix ($okCount/${results.size} subsystems applied)"
    }

    companion object {
        private const val TAG = "GameSessionOrchestrator"
        const val THERMAL_AUTO_RESTORE_C = 50.0f
    }
}
