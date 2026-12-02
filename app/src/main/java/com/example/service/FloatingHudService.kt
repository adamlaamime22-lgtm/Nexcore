package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.NexcoreContainer
import com.example.R
import com.example.model.PerformanceProfile
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MatrixMint
import com.example.ui.theme.ObsidianPanel
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RajdhaniFamily
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.ThermalAmber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class FloatingHudService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var windowLayoutParams: WindowManager.LayoutParams? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val lifecycleOwner = OverlayLifecycleOwner()
    private val fpsState = mutableIntStateOf(60)
    private var frameCount = 0
    private var lastFrameWindowNs = 0L
    private var choreographerRunning = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!choreographerRunning) return
            if (lastFrameWindowNs == 0L) {
                lastFrameWindowNs = frameTimeNanos
            }
            frameCount++
            val elapsedNs = frameTimeNanos - lastFrameWindowNs
            if (elapsedNs >= 1_000_000_000L) {
                val measuredFps = ((frameCount * 1_000_000_000.0) / elapsedNs).roundToInt()
                fpsState.intValue = measuredFps.coerceIn(1, 240)
                frameCount = 0
                lastFrameWindowNs = frameTimeNanos
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        lifecycleOwner.performCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                startForegroundCompat()
                if (Settings.canDrawOverlays(this)) {
                    attachOverlayIfNeeded()
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NEXCORE Tactical HUD Active")
            .setContentText("Live telemetry & quick hardware controls overlay")
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun attachOverlayIfNeeded() {
        if (overlayView != null) return

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 140
        }
        windowLayoutParams = params

        val orchestrator = NexcoreContainer.getOrchestrator(applicationContext)

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent {
                val telemetry by orchestrator.telemetry.collectAsState()
                val session by orchestrator.sessionState.collectAsState()
                val liveFps by fpsState
                var expanded by remember { mutableStateOf(false) }
                var confirmThermal by remember { mutableStateOf(false) }

                FloatingHudOverlayContent(
                    expanded = expanded,
                    fps = liveFps,
                    cpuTempC = telemetry.cpuTempC,
                    batteryTempC = telemetry.batteryTempC,
                    ramPercent = telemetry.ramUsedPercent,
                    profile = session.activeProfile,
                    dndActive = telemetry.dndActive || session.dndActive,
                    thermalOverrideActive = telemetry.thermalOverrideActive,
                    confirmThermalVisible = confirmThermal,
                    onToggleExpand = { expanded = !expanded },
                    onDragDelta = { dx, dy ->
                        windowLayoutParams?.let { lp ->
                            lp.x += dx.roundToInt()
                            lp.y += dy.roundToInt()
                            try {
                                windowManager.updateViewLayout(this@FloatingHudService.overlayView, lp)
                            } catch (_: Exception) {
                            }
                        }
                    },
                    onSelectProfile = { profile ->
                        serviceScope.launch(Dispatchers.IO) {
                            orchestrator.applyGlobalProfile(profile)
                        }
                    },
                    onToggleDnd = {
                        val next = !(telemetry.dndActive || session.dndActive)
                        orchestrator.setDndEnabled(next)
                    },
                    onRequestThermal = {
                        if (telemetry.thermalOverrideActive) {
                            serviceScope.launch(Dispatchers.IO) {
                                orchestrator.setThermalOverride(false)
                            }
                        } else {
                            confirmThermal = true
                        }
                    },
                    onConfirmThermal = {
                        confirmThermal = false
                        serviceScope.launch(Dispatchers.IO) {
                            orchestrator.setThermalOverride(true)
                        }
                    },
                    onCancelThermal = { confirmThermal = false },
                    onFlushRam = {
                        serviceScope.launch(Dispatchers.IO) {
                            orchestrator.flushRamAndBackgroundApps(alsoSuspendMarked = false)
                        }
                    },
                    onCloseHud = { stopSelf() }
                )
            }
        }

        overlayView = composeView
        lifecycleOwner.performResume()
        windowManager.addView(composeView, params)

        choreographerRunning = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    override fun onDestroy() {
        choreographerRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        overlayView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        lifecycleOwner.performDestroy()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "NEXCORE Tactical HUD",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent foreground channel for in-game performance overlay"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private class OverlayLifecycleOwner :
        LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
        override val viewModelStore: ViewModelStore get() = store

        fun performCreate() {
            savedStateController.performRestore(null)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }

        fun performResume() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun performDestroy() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            store.clear()
        }
    }

    companion object {
        const val ACTION_START = "com.example.action.START_HUD"
        const val ACTION_STOP = "com.example.action.STOP_HUD"
        private const val CHANNEL_ID = "nexcore_hud_channel"
        private const val NOTIFICATION_ID = 7701
    }
}

@Composable
private fun FloatingHudOverlayContent(
    expanded: Boolean,
    fps: Int,
    cpuTempC: Float,
    batteryTempC: Float,
    ramPercent: Int,
    profile: PerformanceProfile,
    dndActive: Boolean,
    thermalOverrideActive: Boolean,
    confirmThermalVisible: Boolean,
    onToggleExpand: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onSelectProfile: (PerformanceProfile) -> Unit,
    onToggleDnd: () -> Unit,
    onRequestThermal: () -> Unit,
    onConfirmThermal: () -> Unit,
    onCancelThermal: () -> Unit,
    onFlushRam: () -> Unit,
    onCloseHud: () -> Unit
) {
    val dragModifier = Modifier.pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
            change.consume()
            onDragDelta(dragAmount.x, dragAmount.y)
        }
    }

    AnimatedContent(targetState = expanded, label = "hud_expand") { isExpanded ->
        if (!isExpanded) {
            // Draggable Edge Dock Handle
            Box(
                modifier = dragModifier
                    .clip(RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp, topStart = 4.dp, bottomStart = 4.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ObsidianVoid.copy(alpha = 0.94f), ObsidianPanel.copy(alpha = 0.94f))
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        color = when (profile) {
                            PerformanceProfile.MAX -> CrimsonPulse
                            PerformanceProfile.HIGH -> ElectricCyan
                            PerformanceProfile.AUTO -> MatrixMint
                        },
                        shape = RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp, topStart = 4.dp, bottomStart = 4.dp)
                    )
                    .clickable { onToggleExpand() }
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${fps}FPS",
                        color = ElectricCyan,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${cpuTempC.roundToInt()}°C",
                        color = if (cpuTempC >= 46f) ThermalAmber else Color.White,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(3.dp)
                            .background(CrimsonPulse, RoundedCornerShape(2.dp))
                    )
                }
            }
        } else {
            // Expanded Tactical Control Drawer
            Column(
                modifier = dragModifier
                    .width(280.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianVoid.copy(alpha = 0.95f))
                    .border(1.5.dp, CrimsonPulse.copy(alpha = 0.85f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onToggleExpand() }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = "Collapse HUD",
                            tint = CrimsonPulse,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "NEXCORE HUD",
                            color = Color.White,
                            fontFamily = RajdhaniFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "COLLAPSE",
                            color = ElectricCyan,
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clickable { onToggleExpand() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        IconButton(onClick = onCloseHud, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close HUD",
                                tint = Color(0xFF9AA3B5),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Live Telemetry Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianPanel, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HudMetric("FPS", "$fps", ElectricCyan)
                    HudMetric("CPU", "${cpuTempC.roundToInt()}°C", if (cpuTempC >= 46f) ThermalAmber else MatrixMint)
                    HudMetric("BAT", "${batteryTempC.roundToInt()}°C", Color.White)
                    HudMetric("RAM", "$ramPercent%", if (ramPercent > 80) CrimsonPulse else ElectricCyan)
                }

                Spacer(Modifier.height(8.dp))

                // Profile Switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PerformanceProfile.entries.forEach { p ->
                        val selected = p == profile
                        val accent = when (p) {
                            PerformanceProfile.AUTO -> MatrixMint
                            PerformanceProfile.HIGH -> ElectricCyan
                            PerformanceProfile.MAX -> CrimsonPulse
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) accent.copy(alpha = 0.22f) else ObsidianPanel)
                                .border(1.dp, if (selected) accent else Color(0xFF283044), RoundedCornerShape(8.dp))
                                .clickable { onSelectProfile(p) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.label,
                                color = if (selected) accent else Color(0xFFB5BDCF),
                                fontFamily = RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Quick Toggles: DND, Thermal Override, RAM Flush
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudActionChip(
                        label = if (dndActive) "DND ON" else "DND",
                        icon = Icons.Filled.DoNotDisturbOn,
                        active = dndActive,
                        activeColor = ElectricCyan,
                        modifier = Modifier.weight(1f),
                        onClick = onToggleDnd
                    )
                    HudActionChip(
                        label = if (thermalOverrideActive) "THERM ON" else "THERM",
                        icon = Icons.Filled.Whatshot,
                        active = thermalOverrideActive,
                        activeColor = ThermalAmber,
                        modifier = Modifier.weight(1f),
                        onClick = onRequestThermal
                    )
                    HudActionChip(
                        label = "FLUSH",
                        icon = Icons.Filled.Memory,
                        active = false,
                        activeColor = MatrixMint,
                        modifier = Modifier.weight(1f),
                        onClick = onFlushRam
                    )
                }

                if (confirmThermalVisible) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ThermalAmber.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .border(1.dp, ThermalAmber, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "Enable Thermal Override? Auto-restores at 50°C.",
                            color = ThermalAmber,
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "CANCEL",
                                color = Color.LightGray,
                                fontFamily = RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clickable { onCancelThermal() }
                                    .padding(4.dp)
                            )
                            Text(
                                text = "CONFIRM",
                                color = CrimsonPulse,
                                fontFamily = RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clickable { onConfirmThermal() }
                                    .padding(4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = Color(0xFF7D879C),
            fontFamily = SpaceGroteskFamily,
            fontSize = 9.sp
        )
        Text(
            text = value,
            color = color,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun HudActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeColor.copy(alpha = 0.2f) else ObsidianPanel)
            .border(1.dp, if (active) activeColor else Color(0xFF283044), RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) activeColor else Color(0xFFB5BDCF),
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = if (active) activeColor else Color(0xFFB5BDCF),
            fontFamily = RajdhaniFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}
