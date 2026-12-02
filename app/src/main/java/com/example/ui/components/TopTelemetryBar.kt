package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.HybridMode
import com.example.model.PrivilegeState
import com.example.model.TelemetrySnapshot
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CrimsonPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MatrixMint
import com.example.ui.theme.ObsidianPanel
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.RajdhaniFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.ThermalAmber
import kotlin.math.roundToInt

@Composable
fun TopTelemetryBar(
    telemetry: TelemetrySnapshot,
    privilegeState: PrivilegeState,
    onQuickDeepScan: () -> Unit,
    onReprobePrivileges: () -> Unit,
    onToggleHud: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clusterSummary = if (telemetry.cpuClusters.isEmpty()) {
        "CPU N/A"
    } else {
        telemetry.cpuClusters.joinToString("/") { "${it.currentMhz}" } + " MHz"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianSurface.copy(alpha = 0.92f))
            .border(width = 1.dp, color = BorderSlate)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Brand + Privilege Status Badge
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        when (privilegeState.hybridMode) {
                            HybridMode.FULL_HYBRID -> MatrixMint
                            HybridMode.ROOT_ONLY, HybridMode.SHIZUKU_ONLY -> ElectricCyan
                            HybridMode.UNPRIVILEGED -> ThermalAmber
                        },
                        CircleShape
                    )
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "NEXCORE",
                style = MaterialTheme.typography.titleLarge,
                color = CrimsonPulse,
                fontFamily = RajdhaniFamily,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(10.dp))
            PrivilegeBadgePill(
                label = "SU",
                active = privilegeState.rootGranted,
                activeColor = MatrixMint,
                onClick = onReprobePrivileges,
                testTag = "privilege_root_chip"
            )
            Spacer(Modifier.width(4.dp))
            PrivilegeBadgePill(
                label = "SHIZUKU",
                active = privilegeState.shizukuGranted,
                activeColor = ElectricCyan,
                onClick = onReprobePrivileges,
                testTag = "privilege_shizuku_chip"
            )
        }

        // Real-time Hardware Telemetry Strip
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TelemetryPill(
                icon = Icons.Filled.Thermostat,
                label = "CPU",
                value = "${telemetry.cpuTempC.roundToInt()}°C",
                valueColor = when {
                    telemetry.cpuTempC >= 48f -> CrimsonPulse
                    telemetry.cpuTempC >= 42f -> ThermalAmber
                    else -> MatrixMint
                }
            )
            TelemetryPill(
                icon = Icons.Filled.Thermostat,
                label = "BAT",
                value = "${telemetry.batteryTempC.roundToInt()}°C",
                valueColor = if (telemetry.batteryTempC >= 43f) ThermalAmber else TextPrimary
            )
            TelemetryPill(
                icon = Icons.Filled.Bolt,
                label = "PWR",
                value = "${telemetry.batteryCurrentMa}mA • ${telemetry.batteryWattageW}W",
                valueColor = if (telemetry.isCharging) ElectricCyan else TextPrimary
            )
            TelemetryPill(
                icon = Icons.Filled.Memory,
                label = "RAM",
                value = "${telemetry.ramUsedPercent}% (${telemetry.ramFreeMb}MB free)",
                valueColor = if (telemetry.ramUsedPercent > 80) CrimsonPulse else ElectricCyan
            )
            TelemetryPill(
                icon = Icons.Filled.Refresh,
                label = "CLUSTERS",
                value = clusterSummary,
                valueColor = TextPrimary
            )
            TelemetryPill(
                icon = null,
                label = "DISP",
                value = "${telemetry.currentRefreshRateHz}Hz",
                valueColor = ElectricCyan
            )
        }

        // Quick Actions: Deep Scan & Floating HUD
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .testTag("quick_deep_scan_button")
                    .clip(RoundedCornerShape(8.dp))
                    .background(ElectricCyan.copy(alpha = 0.14f))
                    .border(1.dp, ElectricCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable { onQuickDeepScan() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Radar,
                    contentDescription = "Quick Deep Scan",
                    tint = ElectricCyan,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "DEEP SCAN",
                    fontFamily = RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ElectricCyan
                )
            }

            Row(
                modifier = Modifier
                    .testTag("toggle_floating_hud_button")
                    .clip(RoundedCornerShape(8.dp))
                    .background(CrimsonPulse.copy(alpha = 0.16f))
                    .border(1.dp, CrimsonPulse.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                    .clickable { onToggleHud() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.PictureInPictureAlt,
                    contentDescription = "Launch Floating HUD",
                    tint = CrimsonPulse,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "HUD",
                    fontFamily = RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = CrimsonPulse
                )
            }
        }
    }
}

@Composable
private fun PrivilegeBadgePill(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val color = if (active) activeColor else TextMuted
    Box(
        modifier = Modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = if (active) 0.16f else 0.08f))
            .border(1.dp, color.copy(alpha = if (active) 0.8f else 0.3f), RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = color
        )
    }
}

@Composable
private fun TelemetryPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .background(ObsidianPanel, RoundedCornerShape(7.dp))
            .border(1.dp, BorderSlate.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TextMuted,
                modifier = Modifier.size(12.dp)
            )
            Spacer(Modifier.width(4.dp))
        }
        Column {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 8.sp,
                color = TextMuted
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = valueColor
            )
        }
    }
}
