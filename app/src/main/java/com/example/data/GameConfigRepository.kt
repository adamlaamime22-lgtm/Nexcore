package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.GameAppConfig
import com.example.model.PerformanceProfile
import com.example.model.WhitelistAppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.nexcoreDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nexcore_settings"
)

class GameConfigRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private val am: ActivityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    private val keyGlobalProfile = stringPreferencesKey("global_profile")
    private val keyGameConfigsJson = stringPreferencesKey("game_configs_json")
    private val keyWhitelistPackages = stringSetPreferencesKey("whitelist_packages")
    private val keySuspendPackages = stringSetPreferencesKey("suspend_packages")
    private val keyPinnedGames = stringSetPreferencesKey("pinned_games")
    private val keyAutoHudOnLaunch = booleanPreferencesKey("auto_hud_on_launch")
    private val keyAutoStartBoot = booleanPreferencesKey("auto_start_boot")

    private val defaultWhitelist = setOf(
        "com.whatsapp",
        "com.discord",
        "org.telegram.messenger",
        "com.spotify.music",
        "com.google.android.dialer"
    )

    val globalProfileFlow: Flow<PerformanceProfile> = context.nexcoreDataStore.data.map { prefs ->
        val raw = prefs[keyGlobalProfile] ?: PerformanceProfile.AUTO.name
        PerformanceProfile.entries.firstOrNull { it.name == raw } ?: PerformanceProfile.AUTO
    }

    val whitelistPackagesFlow: Flow<Set<String>> = context.nexcoreDataStore.data.map { prefs ->
        prefs[keyWhitelistPackages] ?: defaultWhitelist
    }

    val suspendPackagesFlow: Flow<Set<String>> = context.nexcoreDataStore.data.map { prefs ->
        prefs[keySuspendPackages] ?: emptySet()
    }

    val pinnedGamesFlow: Flow<Set<String>> = context.nexcoreDataStore.data.map { prefs ->
        prefs[keyPinnedGames] ?: emptySet()
    }

    val autoHudOnLaunchFlow: Flow<Boolean> = context.nexcoreDataStore.data.map { prefs ->
        prefs[keyAutoHudOnLaunch] ?: true
    }

    val autoStartBootFlow: Flow<Boolean> = context.nexcoreDataStore.data.map { prefs ->
        prefs[keyAutoStartBoot] ?: false
    }

    val gameConfigsFlow: Flow<Map<String, GameAppConfig>> = context.nexcoreDataStore.data.map { prefs ->
        parseGameConfigsJson(prefs[keyGameConfigsJson])
    }

    suspend fun setGlobalProfile(profile: PerformanceProfile) {
        context.nexcoreDataStore.edit { it[keyGlobalProfile] = profile.name }
    }

    suspend fun saveGameConfig(config: GameAppConfig) {
        context.nexcoreDataStore.edit { prefs ->
            val current = parseGameConfigsJson(prefs[keyGameConfigsJson]).toMutableMap()
            current[config.packageName] = config
            prefs[keyGameConfigsJson] = serializeGameConfigs(current)
        }
    }

    suspend fun toggleWhitelist(packageName: String, whitelisted: Boolean) {
        context.nexcoreDataStore.edit { prefs ->
            val current = (prefs[keyWhitelistPackages] ?: defaultWhitelist).toMutableSet()
            if (whitelisted) current.add(packageName) else current.remove(packageName)
            prefs[keyWhitelistPackages] = current
        }
    }

    suspend fun toggleSuspendMode(packageName: String, suspend: Boolean) {
        context.nexcoreDataStore.edit { prefs ->
            val current = (prefs[keySuspendPackages] ?: emptySet()).toMutableSet()
            if (suspend) current.add(packageName) else current.remove(packageName)
            prefs[keySuspendPackages] = current
        }
    }

    suspend fun togglePinnedGame(packageName: String, pinned: Boolean) {
        context.nexcoreDataStore.edit { prefs ->
            val current = (prefs[keyPinnedGames] ?: emptySet()).toMutableSet()
            if (pinned) current.add(packageName) else current.remove(packageName)
            prefs[keyPinnedGames] = current
        }
    }

    suspend fun setAutoHudOnLaunch(enabled: Boolean) {
        context.nexcoreDataStore.edit { it[keyAutoHudOnLaunch] = enabled }
    }

    suspend fun setAutoStartBoot(enabled: Boolean) {
        context.nexcoreDataStore.edit { it[keyAutoStartBoot] = enabled }
    }

    suspend fun getAutoStartBootSnapshot(): Boolean = autoStartBootFlow.first()

    suspend fun scanInstalledGames(): List<GameAppConfig> = withContext(Dispatchers.IO) {
        val savedConfigs = gameConfigsFlow.first()
        val pinned = pinnedGamesFlow.first()
        val installed = getLaunchableApps()

        val games = installed.filter { appInfo ->
            val isCategoryGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appInfo.category == ApplicationInfo.CATEGORY_GAME
            } else {
                false
            }
            @Suppress("DEPRECATION")
            val isLegacyGame = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            val matchesKeyword = knownGameSignatures.any { sig ->
                appInfo.packageName.contains(sig, ignoreCase = true)
            }
            appInfo.packageName != context.packageName &&
                (isCategoryGame || isLegacyGame || matchesKeyword || appInfo.packageName in pinned)
        }.map { appInfo ->
            val label = pm.getApplicationLabel(appInfo).toString()
            val saved = savedConfigs[appInfo.packageName]
            saved?.copy(appName = label) ?: GameAppConfig(
                packageName = appInfo.packageName,
                appName = label,
                profile = PerformanceProfile.AUTO,
                targetFps = 60,
                targetRefreshHz = 120,
                resolutionScalePercent = 100,
                enableDnd = true,
                isManuallyAdded = appInfo.packageName in pinned
            )
        }.sortedWith(compareByDescending<GameAppConfig> { it.lastPlayedMs }.thenBy { it.appName })

        games
    }

    suspend fun scanUserAppsForWhitelist(activeGamePackage: String? = null): List<WhitelistAppEntry> =
        withContext(Dispatchers.IO) {
            val whitelist = whitelistPackagesFlow.first()
            val suspendSet = suspendPackagesFlow.first()
            @Suppress("DEPRECATION")
            val runningProcs = try {
                am.runningAppProcesses?.associateBy { it.processName } ?: emptyMap()
            } catch (_: Exception) {
                emptyMap()
            }

            getLaunchableApps()
                .filter { it.packageName != context.packageName && it.packageName != activeGamePackage }
                .map { appInfo ->
                    val label = pm.getApplicationLabel(appInfo).toString()
                    val proc = runningProcs[appInfo.packageName]
                    val estRamMb = if (proc != null) {
                        try {
                            val mem = am.getProcessMemoryInfo(intArrayOf(proc.pid))
                            (mem.firstOrNull()?.totalPss ?: 48_000) / 1024
                        } catch (_: Exception) {
                            64
                        }
                    } else {
                        0
                    }
                    WhitelistAppEntry(
                        packageName = appInfo.packageName,
                        appName = label,
                        isWhitelisted = appInfo.packageName in whitelist,
                        suspendInsteadOfStop = appInfo.packageName in suspendSet,
                        estimatedRamMb = estRamMb,
                        isRunning = proc != null
                    )
                }
                .sortedWith(
                    compareByDescending<WhitelistAppEntry> { it.isWhitelisted }
                        .thenByDescending { it.isRunning }
                        .thenBy { it.appName }
                )
        }

    fun loadAppIcon(packageName: String): Drawable? {
        return try {
            pm.getApplicationIcon(packageName)
        } catch (_: Exception) {
            null
        }
    }

    private fun getLaunchableApps(): List<ApplicationInfo> {
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolveInfos
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
    }

    private fun parseGameConfigsJson(raw: String?): Map<String, GameAppConfig> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val arr = JSONArray(raw)
            val map = mutableMapOf<String, GameAppConfig>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val pkg = obj.getString("packageName")
                val profileName = obj.optString("profile", PerformanceProfile.AUTO.name)
                val profile = PerformanceProfile.entries.firstOrNull { it.name == profileName }
                    ?: PerformanceProfile.AUTO
                map[pkg] = GameAppConfig(
                    packageName = pkg,
                    appName = obj.optString("appName", pkg),
                    profile = profile,
                    targetFps = obj.optInt("targetFps", 60),
                    targetRefreshHz = obj.optInt("targetRefreshHz", 120),
                    resolutionScalePercent = obj.optInt("resolutionScalePercent", 100),
                    enableDnd = obj.optBoolean("enableDnd", true),
                    enableThermalOverride = obj.optBoolean("enableThermalOverride", false),
                    enableBypassCharging = obj.optBoolean("enableBypassCharging", false),
                    suspendNonWhitelisted = obj.optBoolean("suspendNonWhitelisted", false),
                    lastPlayedMs = obj.optLong("lastPlayedMs", 0L),
                    isManuallyAdded = obj.optBoolean("isManuallyAdded", false)
                )
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun serializeGameConfigs(configs: Map<String, GameAppConfig>): String {
        val arr = JSONArray()
        configs.values.forEach { cfg ->
            arr.put(
                JSONObject().apply {
                    put("packageName", cfg.packageName)
                    put("appName", cfg.appName)
                    put("profile", cfg.profile.name)
                    put("targetFps", cfg.targetFps)
                    put("targetRefreshHz", cfg.targetRefreshHz)
                    put("resolutionScalePercent", cfg.resolutionScalePercent)
                    put("enableDnd", cfg.enableDnd)
                    put("enableThermalOverride", cfg.enableThermalOverride)
                    put("enableBypassCharging", cfg.enableBypassCharging)
                    put("suspendNonWhitelisted", cfg.suspendNonWhitelisted)
                    put("lastPlayedMs", cfg.lastPlayedMs)
                    put("isManuallyAdded", cfg.isManuallyAdded)
                }
            )
        }
        return arr.toString()
    }

    companion object {
        private val knownGameSignatures = listOf(
            "pubg", "tencent.ig", "mihoyo", "hoyoverse", "genshin", "honkai",
            "activision.callofduty", "codm", "supercell", "riotgames", "wildrift",
            "mobilelegends", "freefire", "roblox", "minecraft", "fortnite",
            "gameloft", "asphalt", "ea.gp", "ea.game", "square_enix", "epicgames",
            "blizzard", "diablo", "zenless", "wuthering", "kurogame", "arknights"
        )
    }
}
