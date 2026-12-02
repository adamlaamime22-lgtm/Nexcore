package com.example.ui

import android.app.Application
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.NexcoreContainer
import com.example.model.ActiveSessionState
import com.example.model.AiAdviceReport
import com.example.model.ConsoleTab
import com.example.model.DeepScanReport
import com.example.model.GameAppConfig
import com.example.model.PerformanceProfile
import com.example.model.PermissionStatus
import com.example.model.PrivilegeState
import com.example.model.TelemetrySnapshot
import com.example.model.WhitelistAppEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Ready(val report: AiAdviceReport) : AiUiState
}

class GameControlViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    val orchestrator = NexcoreContainer.getOrchestrator(appContext)
    val coordinator = orchestrator.coordinator
    val repository = orchestrator.repository
    private val aiRepository = NexcoreContainer.getAiRepository()

    val privilegeState: StateFlow<PrivilegeState> = coordinator.privilegeState
    val telemetry: StateFlow<TelemetrySnapshot> = orchestrator.telemetry
    val sessionState: StateFlow<ActiveSessionState> = orchestrator.sessionState

    val globalProfile: StateFlow<PerformanceProfile> = repository.globalProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PerformanceProfile.AUTO)

    val autoHudOnLaunch: StateFlow<Boolean> = repository.autoHudOnLaunchFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val autoStartBoot: StateFlow<Boolean> = repository.autoStartBootFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _activeTab = MutableStateFlow(ConsoleTab.CAROUSEL)
    val activeTab: StateFlow<ConsoleTab> = _activeTab.asStateFlow()

    private val _games = MutableStateFlow<List<GameAppConfig>>(emptyList())
    val games: StateFlow<List<GameAppConfig>> = _games.asStateFlow()

    private val _selectedGamePackage = MutableStateFlow<String?>(null)
    val selectedGamePackage: StateFlow<String?> = _selectedGamePackage.asStateFlow()

    private val _whitelistApps = MutableStateFlow<List<WhitelistAppEntry>>(emptyList())
    val whitelistApps: StateFlow<List<WhitelistAppEntry>> = _whitelistApps.asStateFlow()

    private val _whitelistSearch = MutableStateFlow("")
    val whitelistSearch: StateFlow<String> = _whitelistSearch.asStateFlow()

    private val _deepScanReport = MutableStateFlow(DeepScanReport())
    val deepScanReport: StateFlow<DeepScanReport> = _deepScanReport.asStateFlow()

    private val _permissionStatus = MutableStateFlow(PermissionStatus())
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _pendingSafetyAction = MutableStateFlow<SafetyAction?>(null)
    val pendingSafetyAction: StateFlow<SafetyAction?> = _pendingSafetyAction.asStateFlow()

    enum class SafetyAction {
        THERMAL_OVERRIDE,
        BYPASS_CHARGING
    }

    init {
        viewModelScope.launch {
            coordinator.initializeBoth()
            refreshPermissions()
            refreshGamesAndApps()
        }
    }

    fun selectTab(tab: ConsoleTab) {
        _activeTab.value = tab
    }

    fun selectGame(packageName: String) {
        _selectedGamePackage.value = packageName
    }

    fun updateWhitelistSearch(query: String) {
        _whitelistSearch.value = query
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun refreshPermissions() {
        val overlay = Settings.canDrawOverlays(appContext)
        val writeSettings = Settings.System.canWrite(appContext)
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dnd = nm.isNotificationPolicyAccessGranted
        val usageStats = hasUsageStatsPermission()
        _permissionStatus.value = PermissionStatus(
            overlayGranted = overlay,
            usageStatsGranted = usageStats,
            dndPolicyGranted = dnd,
            writeSettingsGranted = writeSettings
        )
    }

    private fun hasUsageStatsPermission(): Boolean {
        return try {
            val usm = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 60_000L, now)
            stats != null && stats.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    fun refreshGamesAndApps() {
        viewModelScope.launch {
            val scannedGames = repository.scanInstalledGames()
            _games.value = scannedGames
            if (_selectedGamePackage.value == null ||
                scannedGames.none { it.packageName == _selectedGamePackage.value }
            ) {
                _selectedGamePackage.value = scannedGames.firstOrNull()?.packageName
            }
            val apps = repository.scanUserAppsForWhitelist(_selectedGamePackage.value)
            _whitelistApps.value = apps
        }
    }

    fun reinitializePrivileges() {
        viewModelScope.launch {
            val rootOk = coordinator.recheckRoot()
            coordinator.requestShizuku()
            _toastMessage.value = "Privilege probe: Root=${if (rootOk) "ACTIVE" else "DENIED"}, Shizuku=${if (privilegeState.value.shizukuGranted) "ACTIVE" else "PENDING"}"
        }
    }

    fun applyGlobalProfile(profile: PerformanceProfile) {
        viewModelScope.launch {
            val msg = orchestrator.applyGlobalProfile(profile)
            _toastMessage.value = msg
        }
    }

    fun updateGameConfig(config: GameAppConfig) {
        viewModelScope.launch {
            repository.saveGameConfig(config)
            _games.value = _games.value.map {
                if (it.packageName == config.packageName) config else it
            }
        }
    }

    fun boostAndLaunchSelectedGame(config: GameAppConfig) {
        viewModelScope.launch {
            val (launched, msg) = orchestrator.boostAndLaunchGame(config)
            _toastMessage.value = msg
            if (launched) {
                refreshGamesAndApps()
            }
        }
    }

    fun endActiveSession() {
        viewModelScope.launch {
            val msg = orchestrator.endGameSessionAndRestore()
            _toastMessage.value = msg
        }
    }

    fun runQuickDeepScan() {
        viewModelScope.launch {
            _deepScanReport.value = _deepScanReport.value.copy(isScanning = true)
            refreshPermissions()
            val report = orchestrator.runQuickDeepScan()
            _deepScanReport.value = report
            refreshGamesAndApps()
            _toastMessage.value = "Deep Scan complete: ${report.installedGamesCount} games, ${report.thermalZonesCount} thermal zones"
        }
    }

    fun requestToggleThermalOverride(enable: Boolean) {
        if (enable) {
            _pendingSafetyAction.value = SafetyAction.THERMAL_OVERRIDE
        } else {
            viewModelScope.launch {
                _toastMessage.value = orchestrator.setThermalOverride(false)
            }
        }
    }

    fun requestToggleBypassCharging(enable: Boolean) {
        if (enable) {
            _pendingSafetyAction.value = SafetyAction.BYPASS_CHARGING
        } else {
            viewModelScope.launch {
                _toastMessage.value = orchestrator.setBypassCharging(false)
            }
        }
    }

    fun confirmSafetyAction() {
        val action = _pendingSafetyAction.value ?: return
        _pendingSafetyAction.value = null
        viewModelScope.launch {
            val msg = when (action) {
                SafetyAction.THERMAL_OVERRIDE -> orchestrator.setThermalOverride(true)
                SafetyAction.BYPASS_CHARGING -> orchestrator.setBypassCharging(true)
            }
            _toastMessage.value = msg
        }
    }

    fun dismissSafetyAction() {
        _pendingSafetyAction.value = null
    }

    fun setCpuGovernor(clusterPath: String, governor: String) {
        viewModelScope.launch {
            val res = coordinator.rootEngine.setCpuClusterGovernor(clusterPath, governor)
            _toastMessage.value = if (res.success) "CPU governor -> $governor" else res.output
        }
    }

    fun setIoScheduler(scheduler: String) {
        viewModelScope.launch {
            val res = coordinator.rootEngine.setIoScheduler(scheduler)
            _toastMessage.value = if (res.success) "I/O scheduler -> $scheduler" else res.output
        }
    }

    fun setSwappiness(value: Int) {
        viewModelScope.launch {
            val res = coordinator.rootEngine.setSwappiness(value)
            _toastMessage.value = if (res.success) "vm.swappiness -> $value" else res.output
        }
    }

    fun setDisplayRefreshRate(hz: Int) {
        viewModelScope.launch {
            val res = coordinator.setRefreshRate(hz)
            _toastMessage.value = if (res.success) "Display locked @ ${hz}Hz" else res.output
        }
    }

    fun setResolutionScale(percent: Int) {
        viewModelScope.launch {
            val res = coordinator.setResolutionScale(percent)
            _toastMessage.value = if (res.success) {
                if (percent >= 100) "Resolution & DPI restored to native"
                else "Display scaled to $percent%"
            } else {
                res.output
            }
        }
    }

    fun toggleDnd(enable: Boolean) {
        val ok = orchestrator.setDndEnabled(enable)
        if (!ok) {
            _toastMessage.value = "Grant DND Policy Access in Permission Dock first"
        }
    }

    fun toggleWhitelist(packageName: String, whitelisted: Boolean) {
        viewModelScope.launch {
            repository.toggleWhitelist(packageName, whitelisted)
            _whitelistApps.value = _whitelistApps.value.map {
                if (it.packageName == packageName) it.copy(isWhitelisted = whitelisted) else it
            }
        }
    }

    fun toggleSuspendMode(packageName: String, suspend: Boolean) {
        viewModelScope.launch {
            repository.toggleSuspendMode(packageName, suspend)
            _whitelistApps.value = _whitelistApps.value.map {
                if (it.packageName == packageName) it.copy(suspendInsteadOfStop = suspend) else it
            }
        }
    }

    fun togglePinAsGame(packageName: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.togglePinnedGame(packageName, pinned)
            refreshGamesAndApps()
            _toastMessage.value = if (pinned) "Added to Game Console" else "Removed from Game Console"
        }
    }

    fun flushRamNow(applySuspendForMarked: Boolean) {
        viewModelScope.launch {
            val (_, msg) = orchestrator.flushRamAndBackgroundApps(alsoSuspendMarked = applySuspendForMarked)
            refreshGamesAndApps()
            _toastMessage.value = msg
        }
    }

    fun toggleFloatingHud(start: Boolean) {
        if (start && !Settings.canDrawOverlays(appContext)) {
            _toastMessage.value = "Grant Overlay Permission (SYSTEM_ALERT_WINDOW) first"
            return
        }
        if (start) {
            orchestrator.startFloatingHud()
            _toastMessage.value = "Floating HUD Edge Dock launched"
        } else {
            orchestrator.stopFloatingHud()
            _toastMessage.value = "Floating HUD stopped"
        }
    }

    fun setAutoHudOnLaunch(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoHudOnLaunch(enabled) }
    }

    fun setAutoStartBoot(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoStartBoot(enabled) }
    }

    fun askAiAdvisor(query: String) {
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            val selected = _games.value.firstOrNull { it.packageName == _selectedGamePackage.value }
            val report = aiRepository.analyzeSetup(
                query = query,
                telemetry = telemetry.value,
                privilegeState = privilegeState.value,
                selectedGame = selected
            )
            _aiState.value = AiUiState.Ready(report)
        }
    }

    fun loadAppIcon(packageName: String) = repository.loadAppIcon(packageName)
}
