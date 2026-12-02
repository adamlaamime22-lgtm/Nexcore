package com.example.engine

import com.example.model.HardwareBaselineSnapshot
import com.example.model.HybridMode
import com.example.model.PerformanceProfile
import com.example.model.PrivilegeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class HybridPrivilegeCoordinator(
    val rootEngine: RootEngine,
    val shizukuEngine: ShizukuEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _rootGranted = MutableStateFlow(false)
    private val _rootAvailable = MutableStateFlow(false)
    private val _isInitializing = MutableStateFlow(true)
    private val _statusLog = MutableStateFlow("Probing Root (libsu) & Shizuku Binder...")

    private val _privilegeState = MutableStateFlow(PrivilegeState())
    val privilegeState: StateFlow<PrivilegeState> = _privilegeState.asStateFlow()

    init {
        scope.launch {
            combine(
                _rootAvailable,
                _rootGranted,
                shizukuEngine.shizukuRunning,
                shizukuEngine.shizukuGranted,
                shizukuEngine.userServiceBound
            ) { rAvail, rGrant, sRun, sGrant, sBound ->
                PrivilegeState(
                    rootAvailable = rAvail,
                    rootGranted = rGrant,
                    shizukuRunning = sRun,
                    shizukuGranted = sGrant,
                    shizukuUserServiceBound = sBound,
                    isInitializing = _isInitializing.value,
                    statusLog = buildStatusText(rGrant, sRun, sGrant, sBound)
                )
            }.collect { state ->
                _privilegeState.value = state
            }
        }
    }

    private fun buildStatusText(
        rootGranted: Boolean,
        shizukuRunning: Boolean,
        shizukuGranted: Boolean,
        userServiceBound: Boolean
    ): String = when {
        rootGranted && shizukuGranted ->
            if (userServiceBound) "HYBRID ACTIVE: Root Kernel + Shizuku Binder Ready"
            else "HYBRID ACTIVE: Root Kernel + Shizuku Granted (Binding IPC)"
        rootGranted ->
            "ROOT ACTIVE: Kernel & SU Framework Fallback Active"
        shizukuGranted ->
            "SHIZUKU ACTIVE: Framework & ADB Optimizations Enabled"
        shizukuRunning ->
            "Shizuku detected — awaiting permission grant"
        else ->
            "Limited Mode: Grant Root (su) or start Shizuku for full control"
    }

    suspend fun initializeBoth() {
        _isInitializing.value = true
        val rootDeferred = scope.async {
            val granted = rootEngine.initializeRoot()
            _rootAvailable.value = granted
            _rootGranted.value = granted
            granted
        }
        shizukuEngine.initialize(requestPermissionIfNeeded = true)
        rootDeferred.await()
        _isInitializing.value = false
        _privilegeState.value = _privilegeState.value.copy(
            isInitializing = false,
            statusLog = buildStatusText(
                _rootGranted.value,
                shizukuEngine.shizukuRunning.value,
                shizukuEngine.shizukuGranted.value,
                shizukuEngine.userServiceBound.value
            )
        )
    }

    suspend fun recheckRoot(): Boolean {
        val granted = rootEngine.initializeRoot()
        _rootAvailable.value = granted
        _rootGranted.value = granted
        return granted
    }

    fun requestShizuku() {
        shizukuEngine.refreshShizukuStatusAndBind(requestPermissionIfNeeded = true)
    }

    // Kernel / Hardware Writes (Root only, safe skip otherwise)
    suspend fun applyKernelProfile(
        profile: PerformanceProfile,
        baseline: HardwareBaselineSnapshot?
    ): List<CommandExecutionResult> {
        if (!_rootGranted.value) {
            return listOf(
                CommandExecutionResult(
                    success = false,
                    output = "Kernel CPU/GPU/VM writes skipped (Root unavailable)",
                    channel = "NONE"
                )
            )
        }
        val cpuRes = rootEngine.applyCpuProfile(profile, baseline)
        val gpuRes = rootEngine.applyGpuProfile(profile, baseline)
        val swappiness = when (profile) {
            PerformanceProfile.MAX -> 10
            PerformanceProfile.HIGH -> 25
            PerformanceProfile.AUTO -> baseline?.swappiness ?: 60
        }
        val sched = when (profile) {
            PerformanceProfile.MAX, PerformanceProfile.HIGH -> null // auto-select fastest available
            PerformanceProfile.AUTO -> baseline?.ioScheduler?.takeIf { it != "unknown" }
        }
        val vmRes = rootEngine.flushDropCachesAndTuneVm(swappiness, sched)
        return listOf(cpuRes, gpuRes, vmRes)
    }

    // Framework Commands (Shizuku primary -> Root fallback)
    private suspend fun runFrameworkCommand(
        shizukuCall: suspend () -> CommandExecutionResult,
        rawShellCommand: String
    ): CommandExecutionResult {
        val mode = _privilegeState.value.hybridMode
        return when (mode) {
            HybridMode.FULL_HYBRID, HybridMode.SHIZUKU_ONLY -> {
                val res = shizukuCall()
                if (res.success || !_rootGranted.value) res
                else rootEngine.execFrameworkFallback(rawShellCommand)
            }
            HybridMode.ROOT_ONLY -> rootEngine.execFrameworkFallback(rawShellCommand)
            HybridMode.UNPRIVILEGED -> CommandExecutionResult(
                false,
                "Framework optimization skipped (grant Shizuku or Root)",
                "NONE"
            )
        }
    }

    suspend fun setGameMode(
        packageName: String,
        profile: PerformanceProfile,
        targetFps: Int
    ): CommandExecutionResult {
        val cmd = when (profile) {
            PerformanceProfile.HIGH, PerformanceProfile.MAX ->
                "cmd game mode performance $packageName && cmd game set --fps $targetFps $packageName"
            PerformanceProfile.AUTO ->
                "cmd game mode standard $packageName"
        }
        return runFrameworkCommand(
            shizukuCall = { shizukuEngine.setGameMode(packageName, profile, targetFps) },
            rawShellCommand = cmd
        )
    }

    suspend fun setRefreshRate(hz: Int): CommandExecutionResult {
        val rate = hz.toFloat()
        val cmd = "settings put system min_refresh_rate $rate && " +
            "settings put system peak_refresh_rate $rate && " +
            "settings put system user_refresh_rate $rate"
        return runFrameworkCommand(
            shizukuCall = { shizukuEngine.setRefreshRate(hz) },
            rawShellCommand = cmd
        )
    }

    suspend fun restoreRefreshRate(minRate: String, peakRate: String): CommandExecutionResult {
        val cmds = buildList {
            if (minRate.isNotBlank() && minRate != "null") add("settings put system min_refresh_rate $minRate")
            else add("settings delete system min_refresh_rate")
            if (peakRate.isNotBlank() && peakRate != "null") add("settings put system peak_refresh_rate $peakRate")
            else add("settings delete system peak_refresh_rate")
        }.joinToString(" ; ")

        return runFrameworkCommand(
            shizukuCall = { shizukuEngine.restoreRefreshRate(minRate, peakRate) },
            rawShellCommand = cmds
        )
    }

    suspend fun setResolutionScale(scalePercent: Int): CommandExecutionResult {
        if (scalePercent >= 100) {
            return runFrameworkCommand(
                shizukuCall = { shizukuEngine.setResolutionScale(100) },
                rawShellCommand = "wm size reset && wm density reset"
            )
        }
        return if (_privilegeState.value.hybridMode == HybridMode.FULL_HYBRID ||
            _privilegeState.value.hybridMode == HybridMode.SHIZUKU_ONLY
        ) {
            shizukuEngine.setResolutionScale(scalePercent)
        } else if (_rootGranted.value) {
            val sizeOut = rootEngine.execFrameworkFallback("wm size").output
            val densityOut = rootEngine.execFrameworkFallback("wm density").output
            val sizeMatch = Regex("Physical size:\\s*(\\d+)x(\\d+)").find(sizeOut)
            val densityMatch = Regex("Physical density:\\s*(\\d+)").find(densityOut)
            if (sizeMatch != null && densityMatch != null) {
                val factor = scalePercent.coerceIn(50, 100) / 100.0
                val newW = ((sizeMatch.groupValues[1].toInt() * factor).toInt() / 2) * 2
                val newH = ((sizeMatch.groupValues[2].toInt() * factor).toInt() / 2) * 2
                val newD = (densityMatch.groupValues[1].toInt() * factor).toInt().coerceAtLeast(160)
                rootEngine.execFrameworkFallback("wm size ${newW}x${newH} && wm density $newD")
            } else {
                CommandExecutionResult(false, "Unable to parse wm size/density", "ROOT")
            }
        } else {
            CommandExecutionResult(false, "Display scaling requires Shizuku or Root", "NONE")
        }
    }

    suspend fun forceStopPackages(packages: List<String>): CommandExecutionResult {
        if (packages.isEmpty()) return CommandExecutionResult(true, "No apps targeted", "NONE")
        val cmd = packages.joinToString(" ; ") { "am force-stop $it" }
        return runFrameworkCommand(
            shizukuCall = { shizukuEngine.forceStopPackages(packages) },
            rawShellCommand = cmd
        )
    }

    suspend fun suspendPackages(packages: List<String>, suspend: Boolean): CommandExecutionResult {
        if (packages.isEmpty()) return CommandExecutionResult(true, "No apps targeted", "NONE")
        val verb = if (suspend) "suspend" else "unsuspend"
        val cmd = packages.joinToString(" ; ") { "pm $verb $it" }
        return runFrameworkCommand(
            shizukuCall = { shizukuEngine.suspendPackages(packages, suspend) },
            rawShellCommand = cmd
        )
    }

    suspend fun readRefreshRateBaseline(): Pair<String, String> {
        return when (_privilegeState.value.hybridMode) {
            HybridMode.FULL_HYBRID, HybridMode.SHIZUKU_ONLY -> shizukuEngine.readRefreshRateSettings()
            HybridMode.ROOT_ONLY -> {
                val minR = rootEngine.execFrameworkFallback("settings get system min_refresh_rate").output.trim()
                val peakR = rootEngine.execFrameworkFallback("settings get system peak_refresh_rate").output.trim()
                minR to peakR
            }
            HybridMode.UNPRIVILEGED -> "" to ""
        }
    }
}
