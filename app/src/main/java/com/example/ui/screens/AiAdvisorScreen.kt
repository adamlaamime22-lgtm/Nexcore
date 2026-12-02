package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PerformanceProfile
import com.example.ui.AiUiState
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
fun AiAdvisorScreen(
    aiState: AiUiState,
    onAskAdvisor: (String) -> Unit,
    onApplyRecommendedProfile: (PerformanceProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("Optimize frame pacing at 120 FPS without hitting 50°C thermal limit") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Explicit In-App Notice per Declined Firebase Policy
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ThermalAmber.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                .border(1.dp, ThermalAmber, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = "Firebase Notice",
                tint = ThermalAmber,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "AI features require Firebase AI Logic. Because Firebase setup was declined, this panel returns clearly labeled local sample tuning recommendations.",
                fontFamily = SpaceGroteskFamily,
                fontSize = 12.sp,
                color = ThermalAmber
            )
        }

        // Query Input + Presets
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface, RoundedCornerShape(12.dp))
                .border(1.dp, BorderSlate, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "NEXCORE AI TUNING ADVISOR (SAMPLE PLACEHOLDER MODE)",
                fontFamily = RajdhaniFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = ElectricCyan
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = BorderSlate,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_advisor_input")
                )
                Button(
                    onClick = { onAskAdvisor(query) },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPulse, contentColor = Color.White),
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.testTag("ai_advisor_submit_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ANALYZE", fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Max 120FPS Competitive",
                    "Cool Sustained 90FPS",
                    "Aggressive RAM Freeup"
                ).forEach { preset ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(ObsidianPanel)
                            .border(1.dp, BorderSlate, RoundedCornerShape(7.dp))
                            .clickable {
                                query = preset
                                onAskAdvisor(preset)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = preset,
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 11.sp,
                            color = ElectricCyan
                        )
                    }
                }
            }
        }

        when (aiState) {
            AiUiState.Idle -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianPanel, RoundedCornerShape(12.dp))
                        .border(1.dp, BorderSlate, RoundedCornerShape(12.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Tap ANALYZE or choose a preset above to preview sample profile recommendations based on your device's live thermals and Root/Shizuku status.",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 13.sp,
                        color = TextMuted
                    )
                }
            }
            AiUiState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianPanel, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ElectricCyan, strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Evaluating live telemetry...", fontFamily = SpaceGroteskFamily, color = TextPrimary)
                }
            }
            is AiUiState.Ready -> {
                val report = aiState.report
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianPanel, RoundedCornerShape(12.dp))
                        .border(1.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = report.headline,
                                fontFamily = RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = TextPrimary
                            )
                            Text(
                                text = "PLACEHOLDER OUTPUT • Recommended: ${report.recommendedProfile.label} @ ${report.recommendedFps} FPS / ${report.recommendedRefreshHz}Hz",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = MatrixMint
                            )
                        }
                        Button(
                            onClick = { onApplyRecommendedProfile(report.recommendedProfile) },
                            colors = ButtonDefaults.buttonColors(containerColor = MatrixMint, contentColor = ObsidianVoid),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "APPLY ${report.recommendedProfile.label}",
                                fontFamily = RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    report.tuningSteps.forEach { step ->
                        Text(
                            text = "• $step",
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                    }

                    Text(
                        text = report.thermalNote,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = ThermalAmber
                    )
                }
            }
        }
    }
}
