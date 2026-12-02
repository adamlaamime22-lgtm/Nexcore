package com.example.engine

import android.util.Log
import com.example.BuildConfig
import com.example.model.ClusterBaseline
import com.example.model.CpuClusterInfo
import com.example.model.GpuInfo
import com.example.model.GpuVendor
import com.example.model.HardwareBaselineSnapshot
import com.example.model.PerformanceProfile
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CommandExecutionResult(
    val success: Boolean,
    val output: String,
    val channel: String
)

class RootEngine {

    init {
        Shell.enableVerboseLogging = BuildConfig.DEBUG
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setFlags(Shell.FLAG_MOUNT_MASTER)
                .setTimeout(10)
        )
    }

    suspend fun initializeRoot(): Boolean = withContext(Dispatchers.IO) {
        try {
            val shell = Shell.getShell()
            shell.isRoot
        } catch (e: Exception) {
            Log.w(TAG, "Root initialization failed or denied", e)
            false
        }
    }

    fun isRootGranted(): Boolean {
        return try {
            Shell.isAppGrantedRoot() == true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun execRoot(vararg commands: String): CommandExecutionResult = withContext(Dispatchers.IO) {
        if (!isRootGranted()) {
            return@withContext CommandExecutionResult(false, "Root permission not granted", "ROOT")
        }
        try {
            val result = Shell.cmd(*commands).exec()
            val combined = (result.out + result.err).joinToString("\n").trim()
            CommandExecutionResult(result.isSuccess, combined, "ROOT")
        } catch (e: Exception) {
            Log.e(TAG, "Root command failed", e)
            CommandExecutionResult(false, e.message ?: "Root exec error", "ROOT")
        }
    }

    private fun readNodeWithFallback(path: String): String? {
        try {
            val file = File(path)
            if (file.canRead()) {
                return file.readText().trim()
            }
        } catch (_: Exception) {
        }
        if (isRootGranted()) {
            val res = Shell.cmd("cat \"$path\" 2>/dev/null").exec()
            if (res.isSuccess && res.out.isNotEmpty()) {
                return res.out.joinToString("\n").trim()
            }
        }
        return null
    }

    suspend fun discoverCpuClusters(): List<CpuClusterInfo> = withContext(Dispatchers.IO) {
        val cpuRoot = File("/sys/devices/system/cpu")
        val seenClusters = mutableSetOf<String>()
        val clusters = mutableListOf<CpuClusterInfo>()

        val cpuDirs = (cpuRoot.listFiles() ?: emptyArray())
            .filter { it.isDirectory && it.name.matches(Regex("cpu\\d+")) }
            .sortedBy { it.name.removePrefix("cpu").toIntOrNull() ?: 0 }

        var clusterIndex = 0
        for (cpuDir in cpuDirs) {
            val freqDir = File(cpuDir, "cpufreq")
            val freqPath = freqDir.absolutePath
            val relatedRaw = readNodeWithFallback("$freqPath/related_cpus")
                ?: readNodeWithFallback("$freqPath/affected_cpus")
                ?: cpuDir.name.removePrefix("cpu")

            val clusterKey = relatedRaw.split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .mapNotNull { it.toIntOrNull() }
                .sorted()
                .joinToString(",")

            if (clusterKey.isBlank() || !seenClusters.add(clusterKey)) continue

            val indices = clusterKey.split(",").mapNotNull { it.toIntOrNull() }
            val governor = readNodeWithFallback("$freqPath/scaling_governor") ?: "unknown"
            val availGovs = readNodeWithFallback("$freqPath/scaling_available_governors")
                ?.split(Regex("\\s+"))?.filter { it.isNotBlank() } ?: emptyList()
            val curFreq = readNodeWithFallback("$freqPath/scaling_cur_freq")?.toLongOrNull() ?: 0L
            val minFreq = readNodeWithFallback("$freqPath/cpuinfo_min_freq")?.toLongOrNull() ?: 0L
            val maxFreq = readNodeWithFallback("$freqPath/cpuinfo_max_freq")?.toLongOrNull() ?: 0L
            val scMin = readNodeWithFallback("$freqPath/scaling_min_freq")?.toLongOrNull() ?: minFreq
            val scMax = readNodeWithFallback("$freqPath/scaling_max_freq")?.toLongOrNull() ?: maxFreq

            if (maxFreq > 0L || governor != "unknown") {
                clusters.add(
                    CpuClusterInfo(
                        clusterId = clusterIndex++,
                        cpuIndices = indices,
                        representativePath = freqPath,
                        governor = governor,
                        availableGovernors = availGovs,
                        currentFreqKhz = curFreq,
                        minFreqKhz = minFreq,
                        maxFreqKhz = maxFreq,
                        scalingMinKhz = scMin,
                        scalingMaxKhz = scMax
                    )
                )
            }
        }
        clusters
    }

    suspend fun detectGpu(): GpuInfo = withContext(Dispatchers.IO) {
        val kgslPath = "/sys/class/kgsl/kgsl-3d0"
        val hasAdreno = File(kgslPath).exists() ||
            (isRootGranted() && Shell.cmd("[ -d $kgslPath ]").exec().isSuccess)

        if (hasAdreno) {
            val curHz = readNodeWithFallback("$kgslPath/gpuclk")?.toLongOrNull()
                ?: readNodeWithFallback("$kgslPath/devfreq/cur_freq")?.toLongOrNull() ?: 0L
            val maxHz = readNodeWithFallback("$kgslPath/max_gpuclk")?.toLongOrNull()
                ?: readNodeWithFallback("$kgslPath/devfreq/max_freq")?.toLongOrNull() ?: 0L
            val avail = (readNodeWithFallback("$kgslPath/gpu_available_frequencies")
                ?: readNodeWithFallback("$kgslPath/devfreq/available_frequencies"))
                ?.split(Regex("\\s+"))
                ?.mapNotNull { it.toLongOrNull()?.let { hz -> (hz / 1_000_000L).toInt() } }
                ?.distinct()?.sorted() ?: emptyList()
            val pwrLevel = readNodeWithFallback("$kgslPath/min_pwrlevel")?.toIntOrNull()
            val maxPwr = readNodeWithFallback("$kgslPath/num_pwrlevels")?.toIntOrNull()?.minus(1)
            val gov = readNodeWithFallback("$kgslPath/devfreq/governor") ?: "msm-adreno-tz"

            return@withContext GpuInfo(
                vendor = GpuVendor.ADRENO,
                basePath = kgslPath,
                currentFreqMhz = (curHz / 1_000_000L).toInt(),
                maxFreqMhz = (maxHz / 1_000_000L).toInt(),
                availableFreqsMhz = avail,
                powerLevel = pwrLevel,
                maxPowerLevel = maxPwr,
                governor = gov
            )
        }

        // Probe Mali devfreq nodes
        val maliCandidates = mutableListOf("/sys/class/misc/mali0/device/devfreq")
        if (isRootGranted()) {
            val probe = Shell.cmd("ls -d /sys/devices/platform/*.mali/devfreq/* /sys/class/devfreq/*mali* /sys/class/devfreq/*gpu* 2>/dev/null | head -n 1").exec()
            val first = probe.out.firstOrNull()?.trim()
            if (!first.isNullOrBlank()) maliCandidates.add(0, first)
        }
        val maliPath = maliCandidates.firstOrNull { path ->
            File(path).exists() || (isRootGranted() && Shell.cmd("[ -d \"$path\" ]").exec().isSuccess)
        }
        if (maliPath != null) {
            val curHz = readNodeWithFallback("$maliPath/cur_freq")?.toLongOrNull() ?: 0L
            val maxHz = readNodeWithFallback("$maliPath/max_freq")?.toLongOrNull() ?: 0L
            val avail = readNodeWithFallback("$maliPath/available_frequencies")
                ?.split(Regex("\\s+"))
                ?.mapNotNull { it.toLongOrNull()?.let { hz -> (hz / 1_000_000L).toInt() } }
                ?.distinct()?.sorted() ?: emptyList()
            val gov = readNodeWithFallback("$maliPath/governor") ?: "simple_ondemand"
            return@withContext GpuInfo(
                vendor = GpuVendor.MALI,
                basePath = maliPath,
                currentFreqMhz = if (curHz > 10_000_000L) (curHz / 1_000_000L).toInt() else (curHz / 1000L).toInt(),
                maxFreqMhz = if (maxHz > 10_000_000L) (maxHz / 1_000_000L).toInt() else (maxHz / 1000L).toInt(),
                availableFreqsMhz = avail,
                governor = gov
            )
        }

        GpuInfo()
    }

    suspend fun discoverIoBlockInfo(): Triple<String, String, List<String>> = withContext(Dispatchers.IO) {
        val candidates = listOf(
            "/sys/block/sda/queue/scheduler",
            "/sys/block/mmcblk0/queue/scheduler",
            "/sys/block/nvme0n1/queue/scheduler",
            "/sys/block/dm-0/queue/scheduler"
        )
        for (path in candidates) {
            val raw = readNodeWithFallback(path) ?: continue
            val tokens = raw.split(Regex("\\s+")).filter { it.isNotBlank() }
            val active = tokens.firstOrNull { it.startsWith("[") && it.endsWith("]") }
                ?.removeSurrounding("[", "]") ?: tokens.firstOrNull() ?: "unknown"
            val cleaned = tokens.map { it.removeSurrounding("[", "]") }
            return@withContext Triple(path, active, cleaned)
        }
        Triple("", "unknown", emptyList())
    }

    suspend fun readSwappiness(): Int = withContext(Dispatchers.IO) {
        readNodeWithFallback("/proc/sys/vm/swappiness")?.toIntOrNull() ?: 60
    }

    suspend fun captureBaselineSnapshot(): HardwareBaselineSnapshot = withContext(Dispatchers.IO) {
        val clusters = discoverCpuClusters().map {
            ClusterBaseline(
                path = it.representativePath,
                governor = it.governor,
                scalingMinKhz = it.scalingMinKhz,
                scalingMaxKhz = it.scalingMaxKhz
            )
        }
        val gpu = detectGpu()
        val (ioPath, ioSched, _) = discoverIoBlockInfo()
        val swappiness = readSwappiness()

        val thermalNodes = mutableMapOf<String, String>()
        val chargingNodes = mutableMapOf<String, String>()
        if (isRootGranted()) {
            val thermalCandidates = listOf(
                "/sys/module/msm_thermal/parameters/enabled",
                "/sys/module/msm_thermal/core_control/enabled",
                "/sys/kernel/msm_thermal/enabled"
            )
            thermalCandidates.forEach { path ->
                readNodeWithFallback(path)?.let { thermalNodes[path] = it }
            }
            val chargingCandidates = listOf(
                "/sys/class/power_supply/battery/input_suspend",
                "/sys/class/power_supply/battery/charging_enabled",
                "/sys/class/oplus_chg/battery/mmi_charging_enable",
                "/sys/devices/platform/charger/bypass_charger"
            )
            chargingCandidates.forEach { path ->
                readNodeWithFallback(path)?.let { chargingNodes[path] = it }
            }
        }

        HardwareBaselineSnapshot(
            clusters = clusters,
            gpuBasePath = gpu.basePath,
            gpuVendor = gpu.vendor,
            gpuGovernor = gpu.governor,
            gpuMinPwrLevel = readNodeWithFallback("${gpu.basePath}/min_pwrlevel")?.toIntOrNull(),
            gpuMaxPwrLevel = readNodeWithFallback("${gpu.basePath}/max_pwrlevel")?.toIntOrNull(),
            gpuThermalPwrLevel = readNodeWithFallback("${gpu.basePath}/thermal_pwrlevel")?.toIntOrNull(),
            gpuMinFreqHz = readNodeWithFallback("${gpu.basePath}/devfreq/min_freq")?.toLongOrNull()
                ?: readNodeWithFallback("${gpu.basePath}/min_freq")?.toLongOrNull(),
            gpuMaxFreqHz = readNodeWithFallback("${gpu.basePath}/devfreq/max_freq")?.toLongOrNull()
                ?: readNodeWithFallback("${gpu.basePath}/max_freq")?.toLongOrNull(),
            ioSchedulerPath = ioPath,
            ioScheduler = ioSched,
            swappiness = swappiness,
            thermalNodeValues = thermalNodes,
            chargingNodeValues = chargingNodes
        )
    }

    suspend fun applyCpuProfile(
        profile: PerformanceProfile,
        baseline: HardwareBaselineSnapshot?
    ): CommandExecutionResult = withContext(Dispatchers.IO) {
        if (!isRootGranted()) {
            return@withContext CommandExecutionResult(false, "Root required for CPU frequency writes", "ROOT")
        }
        val cmds = mutableListOf<String>()
        val clusters = discoverCpuClusters()

        when (profile) {
            PerformanceProfile.MAX -> {
                for (cluster in clusters) {
                    val p = cluster.representativePath
                    val targetGov = if ("performance" in cluster.availableGovernors) "performance"
                    else cluster.availableGovernors.firstOrNull() ?: cluster.governor
                    val maxF = cluster.maxFreqKhz.takeIf { it > 0 } ?: cluster.scalingMaxKhz
                    cmds.add("chmod 644 $p/scaling_governor $p/scaling_min_freq $p/scaling_max_freq 2>/dev/null")
                    cmds.add("echo \"$targetGov\" > $p/scaling_governor")
                    if (maxF > 0) {
                        cmds.add("echo \"$maxF\" > $p/scaling_max_freq")
                        cmds.add("echo \"$maxF\" > $p/scaling_min_freq")
                    }
                }
            }
            PerformanceProfile.HIGH -> {
                for (cluster in clusters) {
                    val p = cluster.representativePath
                    val targetGov = when {
                        "performance" in cluster.availableGovernors -> "performance"
                        "schedutil" in cluster.availableGovernors -> "schedutil"
                        else -> cluster.governor
                    }
                    val maxF = cluster.maxFreqKhz.takeIf { it > 0 } ?: cluster.scalingMaxKhz
                    val boostedMin = ((maxF * 0.70).toLong()).coerceAtLeast(cluster.minFreqKhz)
                    cmds.add("chmod 644 $p/scaling_governor $p/scaling_min_freq $p/scaling_max_freq 2>/dev/null")
                    cmds.add("echo \"$targetGov\" > $p/scaling_governor")
                    if (maxF > 0) {
                        cmds.add("echo \"$maxF\" > $p/scaling_max_freq")
                        cmds.add("echo \"$boostedMin\" > $p/scaling_min_freq")
                    }
                }
            }
            PerformanceProfile.AUTO -> {
                if (baseline != null && baseline.clusters.isNotEmpty()) {
                    for (base in baseline.clusters) {
                        val p = base.path
                        cmds.add("echo \"${base.governor}\" > $p/scaling_governor")
                        if (base.scalingMaxKhz > 0) cmds.add("echo \"${base.scalingMaxKhz}\" > $p/scaling_max_freq")
                        if (base.scalingMinKhz > 0) cmds.add("echo \"${base.scalingMinKhz}\" > $p/scaling_min_freq")
                    }
                } else {
                    for (cluster in clusters) {
                        val p = cluster.representativePath
                        val defaultGov = when {
                            "schedutil" in cluster.availableGovernors -> "schedutil"
                            "interactive" in cluster.availableGovernors -> "interactive"
                            else -> cluster.governor
                        }
                        cmds.add("echo \"$defaultGov\" > $p/scaling_governor")
                        if (cluster.maxFreqKhz > 0) cmds.add("echo \"${cluster.maxFreqKhz}\" > $p/scaling_max_freq")
                        if (cluster.minFreqKhz > 0) cmds.add("echo \"${cluster.minFreqKhz}\" > $p/scaling_min_freq")
                    }
                }
            }
        }
        if (cmds.isEmpty()) return@withContext CommandExecutionResult(false, "No cpufreq nodes detected", "ROOT")
        execRoot(*cmds.toTypedArray())
    }

    suspend fun applyGpuProfile(
        profile: PerformanceProfile,
        baseline: HardwareBaselineSnapshot?
    ): CommandExecutionResult = withContext(Dispatchers.IO) {
        if (!isRootGranted()) {
            return@withContext CommandExecutionResult(false, "Root required for GPU clock writes", "ROOT")
        }
        val gpu = detectGpu()
        if (gpu.basePath.isBlank()) {
            return@withContext CommandExecutionResult(false, "No controllable GPU sysfs path found", "ROOT")
        }
        val p = gpu.basePath
        val cmds = mutableListOf<String>()

        when (gpu.vendor) {
            GpuVendor.ADRENO -> {
                when (profile) {
                    PerformanceProfile.MAX -> {
                        cmds.add("echo 1 > $p/force_clk_on 2>/dev/null")
                        cmds.add("echo 1 > $p/force_bus_on 2>/dev/null")
                        cmds.add("echo 1 > $p/force_rail_on 2>/dev/null")
                        cmds.add("echo 0 > $p/thermal_pwrlevel 2>/dev/null")
                        cmds.add("echo 0 > $p/min_pwrlevel 2>/dev/null")
                        cmds.add("echo 0 > $p/max_pwrlevel 2>/dev/null")
                        cmds.add("echo performance > $p/devfreq/governor 2>/dev/null")
                        if (gpu.maxFreqMhz > 0) {
                            val maxHz = gpu.maxFreqMhz * 1_000_000L
                            cmds.add("echo $maxHz > $p/devfreq/max_freq 2>/dev/null")
                            cmds.add("echo $maxHz > $p/devfreq/min_freq 2>/dev/null")
                        }
                    }
                    PerformanceProfile.HIGH -> {
                        cmds.add("echo 1 > $p/force_clk_on 2>/dev/null")
                        cmds.add("echo 0 > $p/thermal_pwrlevel 2>/dev/null")
                        cmds.add("echo 1 > $p/min_pwrlevel 2>/dev/null")
                        cmds.add("echo msm-adreno-tz > $p/devfreq/governor 2>/dev/null")
                    }
                    PerformanceProfile.AUTO -> {
                        cmds.add("echo 0 > $p/force_clk_on 2>/dev/null")
                        cmds.add("echo 0 > $p/force_bus_on 2>/dev/null")
                        cmds.add("echo 0 > $p/force_rail_on 2>/dev/null")
                        baseline?.gpuThermalPwrLevel?.let { cmds.add("echo $it > $p/thermal_pwrlevel 2>/dev/null") }
                        baseline?.gpuMaxPwrLevel?.let { cmds.add("echo $it > $p/max_pwrlevel 2>/dev/null") }
                        baseline?.gpuMinPwrLevel?.let { cmds.add("echo $it > $p/min_pwrlevel 2>/dev/null") }
                        val gov = baseline?.gpuGovernor?.takeIf { it.isNotBlank() } ?: "msm-adreno-tz"
                        cmds.add("echo \"$gov\" > $p/devfreq/governor 2>/dev/null")
                        baseline?.gpuMinFreqHz?.let { cmds.add("echo $it > $p/devfreq/min_freq 2>/dev/null") }
                        baseline?.gpuMaxFreqHz?.let { cmds.add("echo $it > $p/devfreq/max_freq 2>/dev/null") }
                    }
                }
            }
            GpuVendor.MALI -> {
                when (profile) {
                    PerformanceProfile.MAX -> {
                        cmds.add("echo performance > $p/governor 2>/dev/null")
                        val maxHz = readNodeWithFallback("$p/max_freq")
                        if (!maxHz.isNullOrBlank()) cmds.add("echo $maxHz > $p/min_freq 2>/dev/null")
                    }
                    PerformanceProfile.HIGH -> {
                        cmds.add("echo performance > $p/governor 2>/dev/null")
                    }
                    PerformanceProfile.AUTO -> {
                        val gov = baseline?.gpuGovernor?.takeIf { it.isNotBlank() } ?: "simple_ondemand"
                        cmds.add("echo \"$gov\" > $p/governor 2>/dev/null")
                        baseline?.gpuMinFreqHz?.let { cmds.add("echo $it > $p/min_freq 2>/dev/null") }
                    }
                }
            }
            GpuVendor.UNKNOWN -> {
                return@withContext CommandExecutionResult(false, "Unsupported GPU vendor path", "ROOT")
            }
        }
        execRoot(*cmds.toTypedArray())
    }

    suspend fun setThermalOverride(
        enable: Boolean,
        baseline: HardwareBaselineSnapshot?
    ): CommandExecutionResult = withContext(Dispatchers.IO) {
        if (!isRootGranted()) {
            return@withContext CommandExecutionResult(false, "Root required for thermal override", "ROOT")
        }
        val cmds = mutableListOf<String>()
        if (enable) {
            cmds.add("stop thermal-engine 2>/dev/null")
            cmds.add("stop vendor.thermal-engine 2>/dev/null")
            cmds.add("stop mi_thermald 2>/dev/null")
            cmds.add("for f in /sys/module/msm_thermal/parameters/enabled /sys/module/msm_thermal/core_control/enabled /sys/kernel/msm_thermal/enabled; do [ -w \"\$f\" ] && echo N > \"\$f\"; done")
            cmds.add("for z in /sys/class/thermal/thermal_zone*/mode; do [ -w \"\$z\" ] && echo disabled > \"\$z\" 2>/dev/null; done")
        } else {
            baseline?.thermalNodeValues?.forEach { (path, orig) ->
                cmds.add("[ -w \"$path\" ] && echo \"$orig\" > \"$path\" 2>/dev/null")
            }
            cmds.add("for z in /sys/class/thermal/thermal_zone*/mode; do [ -w \"\$z\" ] && echo enabled > \"\$z\" 2>/dev/null; done")
            cmds.add("start thermal-engine 2>/dev/null")
            cmds.add("start vendor.thermal-engine 2>/dev/null")
            cmds.add("start mi_thermald 2>/dev/null")
        }
        execRoot(*cmds.toTypedArray())
    }

    suspend fun setBypassCharging(
        enable: Boolean,
        baseline: HardwareBaselineSnapshot?
    ): CommandExecutionResult = withContext(Dispatchers.IO) {
        if (!isRootGranted()) {
            return@withContext CommandExecutionResult(false, "Root required for bypass charging flags", "ROOT")
        }
        val cmds = mutableListOf<String>()
        if (enable) {
            cmds.add("if [ -w /sys/class/power_supply/battery/input_suspend ]; then echo 1 > /sys/class/power_supply/battery/input_suspend; fi")
            cmds.add("if [ -w /sys/class/power_supply/battery/charging_enabled ]; then echo 0 > /sys/class/power_supply/battery/charging_enabled; fi")
            cmds.add("if [ -w /sys/class/oplus_chg/battery/mmi_charging_enable ]; then echo 0 > /sys/class/oplus_chg/battery/mmi_charging_enable; fi")
            cmds.add("if [ -w /sys/devices/platform/charger/bypass_charger ]; then echo 1 > /sys/devices/platform/charger/bypass_charger; fi")
        } else {
            if (baseline != null && baseline.chargingNodeValues.isNotEmpty()) {
                baseline.chargingNodeValues.forEach { (path, orig) ->
                    cmds.add("[ -w \"$path\" ] && echo \"$orig\" > \"$path\" 2>/dev/null")
                }
            } else {
                cmds.add("if [ -w /sys/class/power_supply/battery/input_suspend ]; then echo 0 > /sys/class/power_supply/battery/input_suspend; fi")
                cmds.add("if [ -w /sys/class/power_supply/battery/charging_enabled ]; then echo 1 > /sys/class/power_supply/battery/charging_enabled; fi")
                cmds.add("if [ -w /sys/class/oplus_chg/battery/mmi_charging_enable ]; then echo 1 > /sys/class/oplus_chg/battery/mmi_charging_enable; fi")
                cmds.add("if [ -w /sys/devices/platform/charger/bypass_charger ]; then echo 0 > /sys/devices/platform/charger/bypass_charger; fi")
            }
        }
        execRoot(*cmds.toTypedArray())
    }

    suspend fun flushDropCachesAndTuneVm(
        swappiness: Int = 10,
        preferredScheduler: String? = null
    ): CommandExecutionResult = withContext(Dispatchers.IO) {
        if (!isRootGranted()) {
            return@withContext CommandExecutionResult(false, "Root required for VM drop_caches & I/O scheduler", "ROOT")
        }
        val cmds = mutableListOf(
            "sync",
            "echo 3 > /proc/sys/vm/drop_caches",
            "echo $swappiness > /proc/sys/vm/swappiness 2>/dev/null || sysctl -w vm.swappiness=$swappiness 2>/dev/null"
        )
        val (ioPath, _, available) = discoverIoBlockInfo()
        if (ioPath.isNotBlank() && available.isNotEmpty()) {
            val targetSched = preferredScheduler?.takeIf { it in available }
                ?: listOf("kyber", "mq-deadline", "deadline", "noop", "none").firstOrNull { it in available }
            if (targetSched != null) {
                cmds.add("echo \"$targetSched\" > \"$ioPath\" 2>/dev/null")
            }
        }
        execRoot(*cmds.toTypedArray())
    }

    suspend fun setIoScheduler(scheduler: String): CommandExecutionResult = withContext(Dispatchers.IO) {
        val (ioPath, _, _) = discoverIoBlockInfo()
        if (ioPath.isBlank()) return@withContext CommandExecutionResult(false, "No block scheduler node found", "ROOT")
        execRoot("echo \"$scheduler\" > \"$ioPath\"")
    }

    suspend fun setSwappiness(value: Int): CommandExecutionResult = withContext(Dispatchers.IO) {
        val clamped = value.coerceIn(0, 100)
        execRoot("echo $clamped > /proc/sys/vm/swappiness 2>/dev/null || sysctl -w vm.swappiness=$clamped")
    }

    suspend fun setCpuClusterGovernor(clusterPath: String, governor: String): CommandExecutionResult =
        execRoot("echo \"$governor\" > \"$clusterPath/scaling_governor\"")

    suspend fun execFrameworkFallback(command: String): CommandExecutionResult = execRoot(command)

    companion object {
        private const val TAG = "RootEngine"
    }
}
