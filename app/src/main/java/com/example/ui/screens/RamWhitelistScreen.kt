package com.example.ui.screens

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GameAppConfig
import com.example.model.TelemetrySnapshot
import com.example.model.WhitelistAppEntry
import com.example.ui.components.rememberAppIconBitmap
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

@Composable
fun RamWhitelistScreen(
    apps: List<WhitelistAppEntry>,
    games: List<GameAppConfig>,
    searchQuery: String,
    telemetry: TelemetrySnapshot,
    loadAppIcon: (String) -> Drawable?,
    onSearchChange: (String) -> Unit,
    onToggleWhitelist: (String, Boolean) -> Unit,
    onToggleSuspendMode: (String, Boolean) -> Unit,
    onTogglePinGame: (String, Boolean) -> Unit,
    onFlushRamNow: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val gamePackages = games.map { it.packageName }.toSet()
    val filtered = apps.filter {
        searchQuery.isBlank() ||
            it.appName.contains(searchQuery, ignoreCase = true) ||
            it.packageName.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Action & Search Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface, RoundedCornerShape(12.dp))
                .border(1.dp, BorderSlate, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(0.28f)) {
                Text(
                    text = "SMART RAM & WHITELIST",
                    fontFamily = RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = TextPrimary
                )
                Text(
                    text = "${telemetry.ramUsedMb}/${telemetry.ramTotalMb} MB (${telemetry.ramUsedPercent}% used)",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = ElectricCyan
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text("Filter installed apps...", fontFamily = SpaceGroteskFamily, fontSize = 12.sp)
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "Search Apps", tint = ElectricCyan)
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = BorderSlate,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier
                    .weight(0.36f)
                    .testTag("whitelist_search_input")
            )

            Button(
                onClick = { onFlushRamNow(false) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPulse, contentColor = Color.White),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("flush_ram_stop_button")
            ) {
                Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("STOP & FLUSH", fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            Button(
                onClick = { onFlushRamNow(true) },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier.testTag("flush_ram_suspend_button")
            ) {
                Icon(Icons.Filled.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("STOP + SUSPEND", fontFamily = RajdhaniFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        // App List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.packageName }) { app ->
                val iconBitmap = rememberAppIconBitmap(app.packageName, loadAppIcon)
                val isPinnedGame = app.packageName in gamePackages

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianPanel, RoundedCornerShape(10.dp))
                        .border(
                            1.dp,
                            if (app.isWhitelisted) MatrixMint.copy(alpha = 0.6f) else BorderSlate,
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ObsidianVoid),
                            contentAlignment = Alignment.Center
                        ) {
                            if (iconBitmap != null) {
                                Image(
                                    bitmap = iconBitmap,
                                    contentDescription = app.appName,
                                    modifier = Modifier.size(34.dp)
                                )
                            } else {
                                Icon(Icons.Filled.Shield, contentDescription = app.appName, tint = TextMuted)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.appName,
                                fontFamily = SpaceGroteskFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = app.packageName + if (app.isRunning) " • RUNNING (${app.estimatedRamMb}MB)" else "",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = if (app.isRunning) ElectricCyan else TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Pin to Game Console
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (isPinnedGame) CrimsonPulse.copy(alpha = 0.18f) else ObsidianVoid)
                                .border(1.dp, if (isPinnedGame) CrimsonPulse else BorderSlate, RoundedCornerShape(7.dp))
                                .clickable { onTogglePinGame(app.packageName, !isPinnedGame) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.SportsEsports,
                                    contentDescription = "Pin as Game",
                                    tint = if (isPinnedGame) CrimsonPulse else TextMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isPinnedGame) "GAME ✓" else "PIN GAME",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    color = if (isPinnedGame) CrimsonPulse else TextSecondary
                                )
                            }
                        }

                        // Suspend toggle (when not whitelisted)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "SUSPEND",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = if (app.suspendInsteadOfStop && !app.isWhitelisted) ElectricCyan else TextMuted
                            )
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = app.suspendInsteadOfStop,
                                enabled = !app.isWhitelisted,
                                onCheckedChange = { onToggleSuspendMode(app.packageName, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                            )
                        }

                        // Keep-Alive Whitelist toggle
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "KEEP ALIVE",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = if (app.isWhitelisted) MatrixMint else TextMuted
                            )
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = app.isWhitelisted,
                                onCheckedChange = { onToggleWhitelist(app.packageName, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = MatrixMint)
                            )
                        }
                    }
                }
            }
        }
    }
}
