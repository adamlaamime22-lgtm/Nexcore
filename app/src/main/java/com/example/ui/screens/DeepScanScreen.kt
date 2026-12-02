package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DeepScanReport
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
fun DeepScanScreen(
    report: DeepScanReport,
    privilegeState: PrivilegeState,
    telemetry: TelemetrySnapshot,
    onRunDeepScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left: Scan Trigger + Hardware Summary
        Column(
            modifier = Modifier
                .weight(0.52f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "QUICK DEEP SCAN",
                        fontFamily = RajdhaniFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = ElectricCyan
                    )
                    Text(
                        text = privilegeState.statusLog,
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = onRunDeepScan,
                    enabled = !report.isScanning,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.testTag("run_deep_scan_cta")
                ) {
                    if (report.isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianVoid
                        )
                    } else {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("SCAN NOW", fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            ScanStatBox("HYBRID PRIVILEGE MODE", report.privilegeSummary, MatrixMint)
            ScanStatBox(
                "DETECTED GAMES (${report.installedGamesCount})",
                if (report.installedGameNames.isEmpty()) "None auto-detected — pin any app in RAM & Whitelist"
                else report.installedGameNames.joinToString(", "),
                ElectricCyan
            )
            ScanStatBox(
                "CPU CLUSTERS & GOVERNORS",
                if (report.cpuClusterSummary.isEmpty()) "Probing..."
                else report.cpuClusterSummary.joinToString("\n"),
                TextPrimary
            )
            ScanStatBox("GPU & I/O SUBSYSTEM", "${report.gpuSummary}\n${report.ioSummary}", ThermalAmber)

            if (report.diagnosticNotes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianPanel, RoundedCornerShape(10.dp))
                        .border(1.dp, BorderSlate, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "DIAGNOSTIC NOTES",
                        fontFamily = RajdhaniFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    report.diagnosticNotes.forEach { note ->
                        Text(
                            text = "• $note",
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(3.dp))
                    }
                }
            }
        }

        // Right: Live Thermal Zones Matrix
        Column(
            modifier = Modifier
                .weight(0.48f)
                .fillMaxHeight()
                .background(ObsidianPanel, RoundedCornerShape(12.dp))
                .border(1.dp, BorderSlate, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Thermostat, contentDescription = "Thermal Zones", tint = ThermalAmber)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "ACTIVE THERMAL ZONES (${telemetry.thermalZones.size})",
                        fontFamily = RajdhaniFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TextPrimary
                    )
                }
                Text(
                    text = "50°C GUARD ARMED",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = CrimsonPulse
                )
            }
            Spacer(Modifier.height(8.dp))

            val sortedZones = telemetry.thermalZones.sortedByDescending { it.tempCelsius }
            if (sortedZones.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No /sys/class/thermal/thermal_zone* sensors readable on this kernel.",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 12.sp,
                        color = TextMuted
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(sortedZones, key = { it.zoneName }) { zone ->
                        val color = when {
                            zone.tempCelsius >= 50f -> CrimsonPulse
                            zone.tempCelsius >= 43f -> ThermalAmber
                            else -> MatrixMint
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianVoid.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${zone.type} (${zone.zoneName})",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${zone.tempCelsius}°C",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = color
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (zone.tempCelsius / 85f).coerceIn(0f, 1f) },
                                color = color,
                                trackColor = BorderSlate,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanStatBox(label: String, value: String, valueColor: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianPanel, RoundedCornerShape(10.dp))
            .border(1.dp, BorderSlate, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Text(text = label, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = TextMuted)
        Spacer(Modifier.height(3.dp))
        Text(text = value, fontFamily = SpaceGroteskFamily, fontSize = 12.sp, color = valueColor)
    }
}
