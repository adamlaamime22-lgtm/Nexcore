package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PermissionStatus
import com.example.model.PrivilegeState
import com.example.model.TelemetrySnapshot
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MatrixMint
import com.example.ui.theme.ObsidianPanel
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.RajdhaniFamily
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThermalAmber

@Composable
fun HardwareTuningScreen(
    telemetry: TelemetrySnapshot,
    privilegeState: PrivilegeState,
    permissions: PermissionStatus,
    autoHudOnLaunch: Boolean,
    autoStartBoot: Boolean,
    onSetCpuGovernor: (String, String) -> Unit,
    onRequestThermalOverride: (Boolean) -> Unit,
    onRequestBypassCharging: (Boolean) -> Unit,
    onSetIoScheduler: (String) -> Unit,
    onSetSwappiness: (Int) -> Unit,
    onFlushCaches: () -> Unit,
    onSetRefreshRate: (Int) -> Unit,
    onSetResolutionScale: (Int) -> Unit,
    onToggleDnd: (Boolean) -> Unit,
    onToggleAutoHud: (Boolean) -> Unit,
    onToggleAutoStartBoot: (Boolean) -> Unit,
    onRefreshPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var swappinessSlider by remember(telemetry.swappiness) {
        mutableFloatStateOf(telemetry.swappiness.toFloat())
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Column: Root Kernel Controls (CPU, GPU, Thermal & Charging)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(
                title = "KERNEL HARDWARE CONTROL (ROOT / LIBSU)",
                subtitle = if (privilegeState.rootGranted) "Root Active — Direct /sys & /proc Writes Enabled"
                else "Root Unavailable — Displaying Live Read-Only Telemetry",
                accent = if (privilegeState.rootGranted) MatrixMint else ThermalAmber
            )

            // CPU Clusters
            PanelCard(title = "CPU CLUSTERS (/sys/devices/system/cpu)", icon = Icons.Filled.Speed) {
                if (telemetry.cpuClusters.isEmpty()) {
                    Text(
                        text = "No cpufreq clusters exposed by kernel.",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                } else {
                    telemetry.cpuClusters.forEach { cluster ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianVoid.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .border(1.dp, BorderSlate, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${cluster.label} • ${cluster.currentMhz} / ${cluster.maxMhz} MHz",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = "GOV: ${cluster.governor}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = MatrixMint
                                )
                            }
                            if (cluster.availableGovernors.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    cluster.availableGovernors.forEach { gov ->
                                        val selected = gov == cluster.governor
                                        ChipOption(
                                            label = gov,
                                            selected = selected,
                                            accent = if (gov == "performance") CrimsonPulse else ElectricCyan,
                                            onClick = { onSetCpuGovernor(cluster.representativePath, gov) }
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }

            // GPU Control
            PanelCard(title = "GPU ENGINE (${telemetry.gpuInfo.vendor.displayName})", icon = Icons.Filled.Memory) {
                val gpu = telemetry.gpuInfo
                Text(
                    text = if (gpu.basePath.isNotBlank()) {
                        "Node: ${gpu.basePath}\nClock: ${gpu.currentFreqMhz} / ${gpu.maxFreqMhz} MHz • Gov: ${gpu.governor}"
                    } else {
                        "No direct Adreno (kgsl-3d0) or Mali devfreq sysfs node exposed."
                    },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }

            // Thermal & Bypass Charging Overrides (50C Safety Guard)
            PanelCard(title = "THERMAL & POWER OVERRIDE (50°C AUTO-RESTORE)", icon = Icons.Filled.Whatshot) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kernel Thermal Throttling Override",
                            fontFamily = SpaceGroteskFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = "Disables thermal-engine limits during intense sessions. Auto-restores at 50°C.",
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 11.sp,
                            color = ThermalAmber
                        )
                    }
                    Switch(
                        checked = telemetry.thermalOverrideActive,
                        onCheckedChange = onRequestThermalOverride,
                        modifier = Modifier.testTag("thermal_override_switch"),
                        colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPulse)
                    )
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.BatteryChargingFull,
                            contentDescription = "Bypass Charging",
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "Bypass / Direct Power Flag",
                                fontFamily = SpaceGroteskFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = TextPrimary
                            )
                            Text(
                                text = "Writes input_suspend / bypass_charger if supported by kernel.",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = telemetry.bypassChargingActive,
                        onCheckedChange = onRequestBypassCharging,
                        modifier = Modifier.testTag("bypass_charging_switch"),
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                    )
                }
            }
        }

        // Right Column: VM/IO Boost + Shizuku Display + Android Permissions
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(
                title = "SHIZUKU SYSTEM, DISPLAY & VM TUNING",
                subtitle = if (privilegeState.shizukuGranted) "Shizuku Binder IPC Ready"
                else if (privilegeState.rootGranted) "Routing Framework Commands via Root Fallback"
                else "Grant Shizuku or Root to apply system settings",
                accent = ElectricCyan
            )

            // RAM & I/O Boost
            PanelCard(title = "VM CACHES & I/O SCHEDULER", icon = Icons.Filled.Storage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "vm.swappiness: ${swappinessSlider.toInt()}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = ElectricCyan
                    )
                    Button(
                        onClick = onFlushCaches,
                        colors = ButtonDefaults.buttonColors(containerColor = MatrixMint, contentColor = ObsidianVoid),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("drop_caches_button")
                    ) {
                        Text(
                            text = "DROP CACHES (echo 3)",
                            fontFamily = RajdhaniFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Slider(
                    value = swappinessSlider,
                    onValueChange = { swappinessSlider = it },
                    onValueChangeFinished = { onSetSwappiness(swappinessSlider.toInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )

                if (telemetry.availableIoSchedulers.isNotEmpty()) {
                    Text(
                        text = "I/O Scheduler (${telemetry.ioScheduler})",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        telemetry.availableIoSchedulers.forEach { sched ->
                            ChipOption(
                                label = sched,
                                selected = sched == telemetry.ioScheduler,
                                accent = MatrixMint,
                                onClick = { onSetIoScheduler(sched) }
                            )
                        }
                    }
                }
            }

            // Display & Refresh Rate
            PanelCard(title = "DISPLAY REFRESH RATE & WM SCALING", icon = Icons.Filled.DisplaySettings) {
                Text(
                    text = "Lock min_refresh_rate & peak_refresh_rate (Active: ${telemetry.currentRefreshRateHz}Hz)",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(60, 90, 120, 144).forEach { hz ->
                        ChipOption(
                            label = "${hz}Hz",
                            selected = telemetry.currentRefreshRateHz == hz,
                            accent = ElectricCyan,
                            onClick = { onSetRefreshRate(hz) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Resolution / DPI Scaling (wm size & wm density)",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(100 to "NATIVE (100%)", 85 to "85% PRO", 75 to "75% MAX FPS").forEach { (pct, label) ->
                        ChipOption(
                            label = label,
                            selected = false,
                            accent = CrimsonPulse,
                            onClick = { onSetResolutionScale(pct) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Do Not Disturb Mode", fontFamily = SpaceGroteskFamily, fontSize = 12.sp, color = TextPrimary)
                    Switch(checked = telemetry.dndActive, onCheckedChange = onToggleDnd)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Launch Floating HUD with Game", fontFamily = SpaceGroteskFamily, fontSize = 12.sp, color = TextPrimary)
                    Switch(checked = autoHudOnLaunch, onCheckedChange = onToggleAutoHud)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Start Floating HUD on Boot", fontFamily = SpaceGroteskFamily, fontSize = 12.sp, color = TextPrimary)
                    Switch(checked = autoStartBoot, onCheckedChange = onToggleAutoStartBoot)
                }
            }

            // Android Permissions Readiness
            PanelCard(title = "SYSTEM PERMISSIONS DOCK", icon = Icons.Filled.Security) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PermissionButton(
                        label = "Overlay",
                        granted = permissions.overlayGranted,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                    PermissionButton(
                        label = "Usage Stats",
                        granted = permissions.usageStatsGranted,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                    PermissionButton(
                        label = "DND Access",
                        granted = permissions.dndPolicyGranted,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                    PermissionButton(
                        label = "Write Sys",
                        granted = permissions.writeSettingsGranted,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tap any amber badge to grant permission in Android Settings, then tap Refresh.",
                    fontFamily = SpaceGroteskFamily,
                    fontSize = 11.sp,
                    color = TextMuted,
                    modifier = Modifier.clickable { onRefreshPermissions() }
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String, accent: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface, RoundedCornerShape(10.dp))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            fontFamily = RajdhaniFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = accent
        )
        Text(
            text = subtitle,
            fontFamily = SpaceGroteskFamily,
            fontSize = 11.sp,
            color = TextSecondary
        )
    }
}

@Composable
private fun PanelCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianPanel.copy(alpha = 0.92f), RoundedCornerShape(12.dp))
            .border(1.dp, BorderSlate, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = title, tint = ElectricCyan, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = title,
                fontFamily = RajdhaniFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextPrimary
            )
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun ChipOption(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else ObsidianVoid)
            .border(1.dp, if (selected) accent else BorderSlate, RoundedCornerShape(7.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = if (selected) accent else TextSecondary
        )
    }
}

@Composable
private fun PermissionButton(
    label: String,
    granted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val color = if (granted) MatrixMint else ThermalAmber
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (granted) "$label ✓" else label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = color
        )
    }
}
