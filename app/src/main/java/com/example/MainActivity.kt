package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ConsoleTab
import com.example.ui.GameControlViewModel
import com.example.ui.components.TopTelemetryBar
import com.example.ui.screens.AiAdvisorScreen
import com.example.ui.screens.DeepScanScreen
import com.example.ui.screens.GameCarouselScreen
import com.example.ui.screens.HardwareTuningScreen
import com.example.ui.screens.RamWhitelistScreen
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NexcoreTheme
import com.example.ui.theme.ObsidianPanel
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RajdhaniFamily
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.ThermalAmber

class MainActivity : ComponentActivity() {

    private val viewModel: GameControlViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NexcoreTheme {
                NexcoreConsoleApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }
}

@Composable
fun NexcoreConsoleApp(viewModel: GameControlViewModel) {
    val context = LocalContext.current
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val privilegeState by viewModel.privilegeState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val globalProfile by viewModel.globalProfile.collectAsStateWithLifecycle()
    val games by viewModel.games.collectAsStateWithLifecycle()
    val selectedGamePackage by viewModel.selectedGamePackage.collectAsStateWithLifecycle()
    val whitelistApps by viewModel.whitelistApps.collectAsStateWithLifecycle()
    val whitelistSearch by viewModel.whitelistSearch.collectAsStateWithLifecycle()
    val deepScanReport by viewModel.deepScanReport.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val autoHudOnLaunch by viewModel.autoHudOnLaunch.collectAsStateWithLifecycle()
    val autoStartBoot by viewModel.autoStartBoot.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val pendingSafetyAction by viewModel.pendingSafetyAction.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    // BackHandler for secondary tabs inside custom state switching
    BackHandler(enabled = activeTab != ConsoleTab.CAROUSEL) {
        viewModel.selectTab(ConsoleTab.CAROUSEL)
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.28f,
            modifier = Modifier.fillMaxSize()
        )

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                TopTelemetryBar(
                    telemetry = telemetry,
                    privilegeState = privilegeState,
                    onQuickDeepScan = {
                        viewModel.selectTab(ConsoleTab.DEEP_SCAN)
                        viewModel.runQuickDeepScan()
                    },
                    onReprobePrivileges = { viewModel.reinitializePrivileges() },
                    onToggleHud = { viewModel.toggleFloatingHud(true) }
                )

                Row(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavigationRail(
                        containerColor = ObsidianSurface.copy(alpha = 0.92f),
                        contentColor = TextPrimary,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        ConsoleTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            val icon = when (tab) {
                                ConsoleTab.CAROUSEL -> Icons.Filled.SportsEsports
                                ConsoleTab.HARDWARE -> Icons.Filled.Tune
                                ConsoleTab.RAM_WHITELIST -> Icons.Filled.Memory
                                ConsoleTab.DEEP_SCAN -> Icons.Filled.Radar
                                ConsoleTab.AI_ADVISOR -> Icons.Filled.AutoAwesome
                            }
                            val shortName = when (tab) {
                                ConsoleTab.CAROUSEL -> "GAMES"
                                ConsoleTab.HARDWARE -> "KERNEL"
                                ConsoleTab.RAM_WHITELIST -> "RAM"
                                ConsoleTab.DEEP_SCAN -> "SCAN"
                                ConsoleTab.AI_ADVISOR -> "AI"
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = shortName,
                                        fontFamily = RajdhaniFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CrimsonPulse,
                                    selectedTextColor = CrimsonPulse,
                                    indicatorColor = CrimsonPulse.copy(alpha = 0.16f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${shortName.lowercase()}")
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (activeTab) {
                            ConsoleTab.CAROUSEL -> GameCarouselScreen(
                                games = games,
                                selectedGamePackage = selectedGamePackage,
                                globalProfile = globalProfile,
                                sessionState = sessionState,
                                telemetry = telemetry,
                                loadAppIcon = viewModel::loadAppIcon,
                                onSelectGlobalProfile = viewModel::applyGlobalProfile,
                                onSelectGame = viewModel::selectGame,
                                onUpdateGameConfig = viewModel::updateGameConfig,
                                onBoostAndLaunch = viewModel::boostAndLaunchSelectedGame,
                                onEndSession = viewModel::endActiveSession,
                                onOpenPinApps = { viewModel.selectTab(ConsoleTab.RAM_WHITELIST) },
                                onRequestThermalWarning = viewModel::requestToggleThermalOverride
                            )
                            ConsoleTab.HARDWARE -> HardwareTuningScreen(
                                telemetry = telemetry,
                                privilegeState = privilegeState,
                                permissions = permissions,
                                autoHudOnLaunch = autoHudOnLaunch,
                                autoStartBoot = autoStartBoot,
                                onSetCpuGovernor = viewModel::setCpuGovernor,
                                onRequestThermalOverride = viewModel::requestToggleThermalOverride,
                                onRequestBypassCharging = viewModel::requestToggleBypassCharging,
                                onSetIoScheduler = viewModel::setIoScheduler,
                                onSetSwappiness = viewModel::setSwappiness,
                                onFlushCaches = { viewModel.flushRamNow(false) },
                                onSetRefreshRate = viewModel::setDisplayRefreshRate,
                                onSetResolutionScale = viewModel::setResolutionScale,
                                onToggleDnd = viewModel::toggleDnd,
                                onToggleAutoHud = viewModel::setAutoHudOnLaunch,
                                onToggleAutoStartBoot = viewModel::setAutoStartBoot,
                                onRefreshPermissions = viewModel::refreshPermissions
                            )
                            ConsoleTab.RAM_WHITELIST -> RamWhitelistScreen(
                                apps = whitelistApps,
                                games = games,
                                searchQuery = whitelistSearch,
                                telemetry = telemetry,
                                loadAppIcon = viewModel::loadAppIcon,
                                onSearchChange = viewModel::updateWhitelistSearch,
                                onToggleWhitelist = viewModel::toggleWhitelist,
                                onToggleSuspendMode = viewModel::toggleSuspendMode,
                                onTogglePinGame = viewModel::togglePinAsGame,
                                onFlushRamNow = viewModel::flushRamNow
                            )
                            ConsoleTab.DEEP_SCAN -> DeepScanScreen(
                                report = deepScanReport,
                                privilegeState = privilegeState,
                                telemetry = telemetry,
                                onRunDeepScan = viewModel::runQuickDeepScan
                            )
                            ConsoleTab.AI_ADVISOR -> AiAdvisorScreen(
                                aiState = aiState,
                                onAskAdvisor = viewModel::askAiAdvisor,
                                onApplyRecommendedProfile = viewModel::applyGlobalProfile
                            )
                        }
                    }
                }
            }
        }
    }

    // Mandatory Safety Confirmation Dialog for Thermal Override & Bypass Charging
    val safetyAction = pendingSafetyAction
    if (safetyAction != null) {
        val isThermal = safetyAction == GameControlViewModel.SafetyAction.THERMAL_OVERRIDE
        AlertDialog(
            onDismissRequest = viewModel::dismissSafetyAction,
            containerColor = ObsidianPanel,
            title = {
                Text(
                    text = if (isThermal) "THERMAL OVERRIDE WARNING" else "BYPASS CHARGING WARNING",
                    fontFamily = RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    color = ThermalAmber
                )
            },
            text = {
                Text(
                    text = if (isThermal) {
                        "Disabling kernel thermal throttling increases heat output and battery stress. NEXCORE's 50°C Watchdog will automatically restore stock thermal limits if CPU or Battery reaches 50°C."
                    } else {
                        "Enabling kernel bypass charging writes vendor charging-suspend sysfs flags if supported. NEXCORE's 50°C Watchdog will automatically restore normal charging at 50°C."
                    },
                    fontFamily = SpaceGroteskFamily,
                    color = TextPrimary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmSafetyAction,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPulse, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_safety_override_button")
                ) {
                    Text("ENABLE (50°C GUARD)", fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissSafetyAction) {
                    Text("CANCEL", color = ElectricCyan, fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
