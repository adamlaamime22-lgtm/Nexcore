package com.example.model

enum class PerformanceProfile(
    val label: String,
    val tagline: String,
    val defaultTargetFps: Int
) {
    AUTO("AUTO", "Adaptive Balanced Clocks", 60),
    HIGH("HIGH", "Sustained Competitive Boost", 90),
    MAX("MAX", "Locked Peak Hardware Clocks", 120)
}

enum class HybridMode(val label: String, val shortLabel: String) {
    FULL_HYBRID("HYBRID (ROOT + SHIZUKU)", "HYBRID"),
    ROOT_ONLY("ROOT ONLY (SU FALLBACK)", "ROOT"),
    SHIZUKU_ONLY("SHIZUKU ONLY (FRAMEWORK)", "SHIZUKU"),
    UNPRIVILEGED("READ-ONLY TELEMETRY", "LIMITED")
}

enum class ConsoleTab(val label: String) {
    CAROUSEL("CONSOLE"),
    HARDWARE("KERNEL & DISPLAY"),
    RAM_WHITELIST("RAM & WHITELIST"),
    DEEP_SCAN("DEEP SCAN"),
    AI_ADVISOR("AI ADVISOR")
}

data class PrivilegeState(
    val rootAvailable: Boolean = false,
    val rootGranted: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val shizukuUserServiceBound: Boolean = false,
    val isInitializing: Boolean = true,
    val statusLog: String = "Initializing Hybrid Engine..."
) {
    val hybridMode: HybridMode
        get() = when {
            rootGranted && shizukuGranted -> HybridMode.FULL_HYBRID
            rootGranted -> HybridMode.ROOT_ONLY
            shizukuGranted -> HybridMode.SHIZUKU_ONLY
            else -> HybridMode.UNPRIVILEGED
        }
}

data class PermissionStatus(
    val overlayGranted: Boolean = false,
    val usageStatsGranted: Boolean = false,
    val dndPolicyGranted: Boolean = false,
    val writeSettingsGranted: Boolean = false
)

data class CpuClusterInfo(
    val clusterId: Int,
    val cpuIndices: List<Int>,
    val representativePath: String,
    val governor: String,
    val availableGovernors: List<String>,
    val currentFreqKhz: Long,
    val minFreqKhz: Long,
    val maxFreqKhz: Long,
    val scalingMinKhz: Long,
    val scalingMaxKhz: Long
) {
    val currentMhz: Int get() = (currentFreqKhz / 1000L).toInt()
    val minMhz: Int get() = (minFreqKhz / 1000L).toInt()
    val maxMhz: Int get() = (maxFreqKhz / 1000L).toInt()
    val label: String
        get() = if (cpuIndices.size == 1) "CPU${cpuIndices.first()}"
        else "CPU${cpuIndices.first()}-${cpuIndices.last()}"
}

enum class GpuVendor(val displayName: String) {
    ADRENO("Qualcomm Adreno"),
    MALI("ARM Mali / Immortalis"),
    UNKNOWN("Generic / Read-Only GPU")
}

data class GpuInfo(
    val vendor: GpuVendor = GpuVendor.UNKNOWN,
    val basePath: String = "",
    val currentFreqMhz: Int = 0,
    val maxFreqMhz: Int = 0,
    val availableFreqsMhz: List<Int> = emptyList(),
    val powerLevel: Int? = null,
    val maxPowerLevel: Int? = null,
    val governor: String = "unknown"
)

data class ThermalZoneInfo(
    val zoneName: String,
    val type: String,
    val tempCelsius: Float
)

data class TelemetrySnapshot(
    val cpuTempC: Float = 0f,
    val batteryTempC: Float = 0f,
    val batteryCurrentMa: Int = 0,
    val batteryVoltageMv: Int = 0,
    val batteryWattageW: Float = 0f,
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val ramUsedPercent: Int = 0,
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val ramFreeMb: Long = 0L,
    val cpuClusters: List<CpuClusterInfo> = emptyList(),
    val gpuInfo: GpuInfo = GpuInfo(),
    val currentRefreshRateHz: Int = 60,
    val supportedRefreshRates: List<Int> = listOf(60),
    val ioScheduler: String = "unknown",
    val ioBlockPath: String = "",
    val availableIoSchedulers: List<String> = emptyList(),
    val swappiness: Int = 60,
    val thermalZones: List<ThermalZoneInfo> = emptyList(),
    val thermalOverrideActive: Boolean = false,
    val bypassChargingActive: Boolean = false,
    val dndActive: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class GameAppConfig(
    val packageName: String,
    val appName: String,
    val profile: PerformanceProfile = PerformanceProfile.AUTO,
    val targetFps: Int = 60,
    val targetRefreshHz: Int = 120,
    val resolutionScalePercent: Int = 100,
    val enableDnd: Boolean = true,
    val enableThermalOverride: Boolean = false,
    val enableBypassCharging: Boolean = false,
    val suspendNonWhitelisted: Boolean = false,
    val lastPlayedMs: Long = 0L,
    val isManuallyAdded: Boolean = false
)

data class WhitelistAppEntry(
    val packageName: String,
    val appName: String,
    val isWhitelisted: Boolean,
    val suspendInsteadOfStop: Boolean = false,
    val estimatedRamMb: Int = 0,
    val isRunning: Boolean = false
)

data class ClusterBaseline(
    val path: String,
    val governor: String,
    val scalingMinKhz: Long,
    val scalingMaxKhz: Long
)

data class HardwareBaselineSnapshot(
    val capturedAtMs: Long = System.currentTimeMillis(),
    val clusters: List<ClusterBaseline> = emptyList(),
    val gpuBasePath: String = "",
    val gpuVendor: GpuVendor = GpuVendor.UNKNOWN,
    val gpuGovernor: String = "",
    val gpuMinPwrLevel: Int? = null,
    val gpuMaxPwrLevel: Int? = null,
    val gpuThermalPwrLevel: Int? = null,
    val gpuMinFreqHz: Long? = null,
    val gpuMaxFreqHz: Long? = null,
    val ioSchedulerPath: String = "",
    val ioScheduler: String = "",
    val swappiness: Int = 60,
    val minRefreshRate: String = "",
    val peakRefreshRate: String = "",
    val wmSizeModified: Boolean = false,
    val wmDensityModified: Boolean = false,
    val thermalNodeValues: Map<String, String> = emptyMap(),
    val chargingNodeValues: Map<String, String> = emptyMap(),
    val stoppedServices: List<String> = emptyList(),
    val suspendedPackages: List<String> = emptyList()
)

data class DeepScanReport(
    val scannedAtMs: Long = System.currentTimeMillis(),
    val isScanning: Boolean = false,
    val installedGamesCount: Int = 0,
    val installedGameNames: List<String> = emptyList(),
    val thermalZonesCount: Int = 0,
    val hottestZoneLabel: String = "N/A",
    val hottestZoneTempC: Float = 0f,
    val cpuClusterSummary: List<String> = emptyList(),
    val gpuSummary: String = "Not probed",
    val ioSummary: String = "Not probed",
    val privilegeSummary: String = "Pending",
    val diagnosticNotes: List<String> = emptyList()
)

data class ActiveSessionState(
    val activeGamePackage: String? = null,
    val activeGameName: String? = null,
    val activeProfile: PerformanceProfile = PerformanceProfile.AUTO,
    val targetFps: Int = 60,
    val targetRefreshHz: Int = 60,
    val resolutionScalePercent: Int = 100,
    val thermalOverrideActive: Boolean = false,
    val bypassChargingActive: Boolean = false,
    val dndActive: Boolean = false,
    val thermalWatchdogTripped: Boolean = false,
    val lastBoostSummary: String = "",
    val reclaimedRamMb: Int = 0,
    val suspendedPackages: List<String> = emptyList()
)

data class AiAdviceReport(
    val headline: String,
    val recommendedProfile: PerformanceProfile,
    val recommendedFps: Int,
    val recommendedRefreshHz: Int,
    val tuningSteps: List<String>,
    val thermalNote: String,
    val isPlaceholder: Boolean = true
)
