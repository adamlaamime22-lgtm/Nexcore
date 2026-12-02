package com.example.engine

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import com.example.BuildConfig
import com.example.model.PerformanceProfile
import com.example.shizuku.IShizukuShellService
import com.example.shizuku.ShizukuShellService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

class ShizukuEngine(private val context: Context) {

    private val _shizukuRunning = MutableStateFlow(false)
    val shizukuRunning: StateFlow<Boolean> = _shizukuRunning.asStateFlow()

    private val _shizukuGranted = MutableStateFlow(false)
    val shizukuGranted: StateFlow<Boolean> = _shizukuGranted.asStateFlow()

    private val _userServiceBound = MutableStateFlow(false)
    val userServiceBound: StateFlow<Boolean> = _userServiceBound.asStateFlow()

    private var shellService: IShizukuShellService? = null
    private var bindDeferred: CompletableDeferred<IShizukuShellService?>? = null
    private val bindMutex = Mutex()
    private var listenersRegistered = false

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShizukuShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("nexcore_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(1)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val stub = service?.let { IShizukuShellService.Stub.asInterface(it) }
            shellService = stub
            _userServiceBound.value = stub != null
            bindDeferred?.complete(stub)
            Log.d(TAG, "Shizuku UserService connected: ${stub != null}")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            _userServiceBound.value = false
            Log.w(TAG, "Shizuku UserService disconnected")
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshShizukuStatusAndBind()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        _shizukuRunning.value = false
        _shizukuGranted.value = false
        _userServiceBound.value = false
        shellService = null
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_CODE) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                _shizukuGranted.value = granted
                if (granted) {
                    bindUserServiceAsync()
                }
            }
        }

    fun initialize(requestPermissionIfNeeded: Boolean = true) {
        if (!listenersRegistered) {
            try {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
                listenersRegistered = true
            } catch (e: Exception) {
                Log.w(TAG, "Failed to register Shizuku listeners", e)
            }
        }
        refreshShizukuStatusAndBind(requestPermissionIfNeeded)
    }

    fun refreshShizukuStatusAndBind(requestPermissionIfNeeded: Boolean = true) {
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Exception) {
            false
        }
        _shizukuRunning.value = alive
        if (!alive) {
            _shizukuGranted.value = false
            _userServiceBound.value = false
            return
        }

        val granted = try {
            if (Shizuku.isPreV11()) {
                false
            } else {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }
        } catch (_: Exception) {
            false
        }
        _shizukuGranted.value = granted

        if (granted) {
            bindUserServiceAsync()
        } else if (requestPermissionIfNeeded) {
            requestPermission()
        }
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() &&
                !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
            ) {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_CODE)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Shizuku requestPermission failed", e)
        }
    }

    private fun bindUserServiceAsync() {
        if (shellService != null) return
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (e: Exception) {
            Log.e(TAG, "bindUserService failed", e)
        }
    }

    private suspend fun ensureService(): IShizukuShellService? = withContext(Dispatchers.IO) {
        shellService?.let { return@withContext it }
        if (!_shizukuRunning.value || !_shizukuGranted.value) return@withContext null

        val deferred = bindMutex.withLock {
            shellService?.let { return@withLock null }
            val existing = bindDeferred
            if (existing != null && !existing.isCompleted) {
                existing
            } else {
                CompletableDeferred<IShizukuShellService?>().also {
                    bindDeferred = it
                    try {
                        Shizuku.bindUserService(userServiceArgs, serviceConnection)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to bind Shizuku UserService", e)
                        it.complete(null)
                    }
                }
            }
        }
        if (shellService != null) return@withContext shellService
        withTimeoutOrNull(3000L) { deferred?.await() } ?: shellService
    }

    suspend fun execShell(command: String): CommandExecutionResult = withContext(Dispatchers.IO) {
        val service = ensureService()
        if (service != null) {
            return@withContext try {
                val out = service.execCommand(command)
                CommandExecutionResult(!out.startsWith("ERROR:"), out, "SHIZUKU")
            } catch (e: Exception) {
                Log.e(TAG, "Shizuku AIDL exec failed", e)
                CommandExecutionResult(false, e.message ?: "Shizuku IPC error", "SHIZUKU")
            }
        }
        CommandExecutionResult(false, "Shizuku UserService unavailable", "SHIZUKU")
    }

    suspend fun setGameMode(
        packageName: String,
        profile: PerformanceProfile,
        targetFps: Int
    ): CommandExecutionResult {
        val cmd = when (profile) {
            PerformanceProfile.HIGH, PerformanceProfile.MAX -> {
                "cmd game mode performance $packageName && cmd game set --fps $targetFps $packageName"
            }
            PerformanceProfile.AUTO -> {
                "cmd game mode standard $packageName"
            }
        }
        return execShell(cmd)
    }

    suspend fun setRefreshRate(hz: Int): CommandExecutionResult {
        val rate = hz.toFloat()
        return execShell(
            "settings put system min_refresh_rate $rate && " +
                "settings put system peak_refresh_rate $rate && " +
                "settings put system user_refresh_rate $rate"
        )
    }

    suspend fun restoreRefreshRate(minRate: String, peakRate: String): CommandExecutionResult {
        val cmds = mutableListOf<String>()
        if (minRate.isNotBlank() && minRate != "null") {
            cmds.add("settings put system min_refresh_rate $minRate")
        } else {
            cmds.add("settings delete system min_refresh_rate")
        }
        if (peakRate.isNotBlank() && peakRate != "null") {
            cmds.add("settings put system peak_refresh_rate $peakRate")
        } else {
            cmds.add("settings delete system peak_refresh_rate")
        }
        return execShell(cmds.joinToString(" ; "))
    }

    suspend fun readRefreshRateSettings(): Pair<String, String> {
        val minRes = execShell("settings get system min_refresh_rate")
        val peakRes = execShell("settings get system peak_refresh_rate")
        return minRes.output.trim() to peakRes.output.trim()
    }

    suspend fun setResolutionScale(scalePercent: Int): CommandExecutionResult {
        if (scalePercent >= 100) {
            return execShell("wm size reset && wm density reset")
        }
        val sizeOut = execShell("wm size").output
        val densityOut = execShell("wm density").output
        val sizeMatch = Regex("Physical size:\\s*(\\d+)x(\\d+)").find(sizeOut)
        val densityMatch = Regex("Physical density:\\s*(\\d+)").find(densityOut)
        if (sizeMatch == null || densityMatch == null) {
            return CommandExecutionResult(false, "Unable to parse physical wm size/density", "SHIZUKU")
        }
        val baseW = sizeMatch.groupValues[1].toInt()
        val baseH = sizeMatch.groupValues[2].toInt()
        val baseD = densityMatch.groupValues[1].toInt()
        val factor = scalePercent.coerceIn(50, 100) / 100.0
        val newW = ((baseW * factor).toInt() / 2) * 2
        val newH = ((baseH * factor).toInt() / 2) * 2
        val newD = (baseD * factor).toInt().coerceAtLeast(160)
        return execShell("wm size ${newW}x${newH} && wm density $newD")
    }

    suspend fun forceStopPackages(packages: List<String>): CommandExecutionResult {
        if (packages.isEmpty()) return CommandExecutionResult(true, "No apps to stop", "SHIZUKU")
        val cmd = packages.joinToString(" ; ") { pkg -> "am force-stop $pkg" }
        return execShell(cmd)
    }

    suspend fun suspendPackages(packages: List<String>, suspend: Boolean): CommandExecutionResult {
        if (packages.isEmpty()) return CommandExecutionResult(true, "No apps to suspend", "SHIZUKU")
        val verb = if (suspend) "suspend" else "unsuspend"
        val cmd = packages.joinToString(" ; ") { pkg -> "pm $verb $pkg" }
        return execShell(cmd)
    }

    fun cleanup() {
        try {
            if (listenersRegistered) {
                Shizuku.removeBinderReceivedListener(binderReceivedListener)
                Shizuku.removeBinderDeadListener(binderDeadListener)
                Shizuku.removeRequestPermissionResultListener(permissionResultListener)
                listenersRegistered = false
            }
            if (shellService != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "ShizukuEngine"
        private const val SHIZUKU_PERMISSION_CODE = 10042
    }
}
