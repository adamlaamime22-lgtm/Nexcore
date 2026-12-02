package com.example.ui.screens

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ActiveSessionState
import com.example.model.GameAppConfig
import com.example.model.PerformanceProfile
import com.example.model.TelemetrySnapshot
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
import com.example.ui.theme.ThermalAmber

@Composable
fun GameCarouselScreen(
    games: List<GameAppConfig>,
    selectedGamePackage: String?,
    globalProfile: PerformanceProfile,
    sessionState: ActiveSessionState,
    telemetry: TelemetrySnapshot,
    loadAppIcon: (String) -> Drawable?,
    onSelectGlobalProfile: (PerformanceProfile) -> Unit,
    onSelectGame: (String) -> Unit,
    onUpdateGameConfig: (GameAppConfig) -> Unit,
    onBoostAndLaunch: (GameAppConfig) -> Unit,
    onEndSession: () -> Unit,
    onOpenPinApps: () -> Unit,
    onRequestThermalWarning: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedGame = games.firstOrNull { it.packageName == selectedGamePackage } ?: games.firstOrNull()
    val listState = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left 62%: Global Mode Bar + Game Carousel Console
        Column(
            modifier = Modifier
                .weight(0.62f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Global Performance Mode + Active Session Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface.copy(alpha = 0.88f), RoundedCornerShape(12.dp))
                    .border(1.dp, BorderSlate, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "GLOBAL ENGINE PROFILE",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                    Text(
                        text = globalProfile.tagline,
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PerformanceProfile.entries.forEach { profile ->
                        val active = profile == globalProfile
                        val accent = profileAccent(profile)
                        Box(
                            modifier = Modifier
                                .testTag("global_profile_${profile.label.lowercase()}")
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) accent.copy(alpha = 0.22f) else ObsidianPanel)
                                .border(
                                    1.dp,
                                    if (active) accent else BorderSlate,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectGlobalProfile(profile) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = profile.label,
                                fontFamily = RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (active) accent else TextSecondary
                            )
                        }
                    }
                }
            }

            if (sessionState.activeGamePackage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CrimsonPulse.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        .border(1.dp, CrimsonPulse, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ACTIVE SESSION: ${sessionState.activeGameName ?: sessionState.activeGamePackage}",
                            fontFamily = RajdhaniFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = TextPrimary
                        )
                        Text(
                            text = sessionState.lastBoostSummary,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = ElectricCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(
                        modifier = Modifier
                            .testTag("end_session_restore_button")
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianVoid)
                            .border(1.dp, MatrixMint, RoundedCornerShape(8.dp))
                            .clickable { onEndSession() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Restore,
                            contentDescription = "Restore Stock Clocks",
                            tint = MatrixMint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "RESTORE",
                            fontFamily = RajdhaniFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MatrixMint
                        )
                    }
                }
            }

            // Game Carousel Area
            if (games.isEmpty()) {
                EmptyGameLibraryCard(
                    onOpenPinApps = onOpenPinApps,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                LazyRow(
                    state = listState,
                    flingBehavior = flingBehavior,
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(games, key = { it.packageName }) { game ->
                        val isSelected = game.packageName == selectedGame?.packageName
                        GameCarouselCard(
                            game = game,
                            selected = isSelected,
                            loadAppIcon = loadAppIcon,
                            onClick = { onSelectGame(game.packageName) },
                            onLaunch = { onBoostAndLaunch(game) }
                        )
                    }
                }
            }
        }

        // Right 38%: Tactical Per-Game Config & Boost Launcher Dock
        Column(
            modifier = Modifier
                .weight(0.38f)
                .fillMaxHeight()
                .background(ObsidianSurface.copy(alpha = 0.92f), RoundedCornerShape(14.dp))
                .border(1.dp, BorderSlate, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            if (selectedGame == null) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsEsports,
                        contentDescription = "No Game Selected",
                        tint = ElectricCyan,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "NO GAME SELECTED",
                        fontFamily = RajdhaniFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Pin any installed app from RAM & Whitelist to configure per-game clocks and launch Boost.",
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedGame.appName.uppercase(),
                                fontFamily = RajdhaniFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedGame.packageName,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(
                                    profileAccent(selectedGame.profile).copy(alpha = 0.2f),
                                    RoundedCornerShape(6.dp)
                                )
                                .border(
                                    1.dp,
                                    profileAccent(selectedGame.profile),
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = selectedGame.profile.label,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = profileAccent(selectedGame.profile)
                            )
                        }
                    }

                    // Per-Game Profile
                    Text(
                        text = "PER-GAME PROFILE",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PerformanceProfile.entries.forEach { p ->
                            val selected = p == selectedGame.profile
                            val accent = profileAccent(p)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) accent.copy(alpha = 0.2f) else ObsidianPanel)
                                    .border(1.dp, if (selected) accent else BorderSlate, RoundedCornerShape(8.dp))
                                    .clickable {
                                        onUpdateGameConfig(
                                            selectedGame.copy(
                                                profile = p,
                                                targetFps = p.defaultTargetFps
                                            )
                                        )
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = p.label,
                                    fontFamily = RajdhaniFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (selected) accent else TextSecondary
                                )
                            }
                        }
                    }

                    // Target FPS & Refresh Rate
                    val hzOptions = (telemetry.supportedRefreshRates + listOf(60, 90, 120, 144))
                        .distinct()
                        .sorted()
                    Text(
                        text = "CMD GAME FPS & REFRESH RATE LOCK",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        hzOptions.take(4).forEach { hz ->
                            val active = selectedGame.targetRefreshHz == hz
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) ElectricCyan.copy(alpha = 0.18f) else ObsidianPanel)
                                    .border(1.dp, if (active) ElectricCyan else BorderSlate, RoundedCornerShape(8.dp))
                                    .clickable {
                                        onUpdateGameConfig(
                                            selectedGame.copy(targetRefreshHz = hz, targetFps = hz)
                                        )
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${hz}Hz",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (active) ElectricCyan else TextSecondary
                                )
                            }
                        }
                    }

                    // Resolution Scale
                    Text(
                        text = "WM RESOLUTION SCALE",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(100, 85, 75).forEach { pct ->
                            val active = selectedGame.resolutionScalePercent == pct
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) MatrixMint.copy(alpha = 0.16f) else ObsidianPanel)
                                    .border(1.dp, if (active) MatrixMint else BorderSlate, RoundedCornerShape(8.dp))
                                    .clickable {
                                        onUpdateGameConfig(selectedGame.copy(resolutionScalePercent = pct))
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (pct == 100) "NATIVE" else "${pct}%",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (active) MatrixMint else TextSecondary
                                )
                            }
                        }
                    }

                    // Toggles
                    CompactToggleRow(
                        label = "Gaming DND Priority",
                        icon = Icons.Filled.DoNotDisturbOn,
                        checked = selectedGame.enableDnd,
                        accentColor = ElectricCyan,
                        onCheckedChange = {
                            onUpdateGameConfig(selectedGame.copy(enableDnd = it))
                        }
                    )
                    CompactToggleRow(
                        label = "pm suspend Marked Apps",
                        icon = Icons.Filled.PauseCircle,
                        checked = selectedGame.suspendNonWhitelisted,
                        accentColor = MatrixMint,
                        onCheckedChange = {
                            onUpdateGameConfig(selectedGame.copy(suspendNonWhitelisted = it))
                        }
                    )
                    CompactToggleRow(
                        label = "Thermal Override (50°C Guard)",
                        icon = Icons.Filled.Whatshot,
                        checked = selectedGame.enableThermalOverride,
                        accentColor = ThermalAmber,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                onRequestThermalWarning(true)
                            }
                            onUpdateGameConfig(selectedGame.copy(enableThermalOverride = wantEnable))
                        }
                    )
                }

                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = { onBoostAndLaunch(selectedGame) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonPulse,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .testTag("boost_and_launch_button")
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = "Boost and Launch",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "BOOST & LAUNCH",
                        fontFamily = RajdhaniFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        letterSpacing = 1.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun GameCarouselCard(
    game: GameAppConfig,
    selected: Boolean,
    loadAppIcon: (String) -> Drawable?,
    onClick: () -> Unit,
    onLaunch: () -> Unit
) {
    val iconBitmap = rememberAppIconBitmap(game.packageName, loadAppIcon)
    val accent = profileAccent(game.profile)

    Box(
        modifier = Modifier
            .testTag("game_card_${game.packageName}")
            .width(260.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianPanel)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else BorderSlate,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_game_banner),
            contentDescription = "${game.appName} banner",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianVoid.copy(alpha = 0.30f),
                            ObsidianVoid.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianVoid.copy(alpha = 0.8f))
                        .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap,
                            contentDescription = game.appName,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.SportsEsports,
                            contentDescription = game.appName,
                            tint = accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .background(ObsidianVoid.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                        .border(1.dp, accent, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${game.profile.label} • ${game.targetRefreshHz}Hz",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = accent
                    )
                }
            }

            Column {
                Text(
                    text = game.appName,
                    fontFamily = RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Target ${game.targetFps} FPS • Scale ${game.resolutionScalePercent}%",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) CrimsonPulse else ObsidianSurface.copy(alpha = 0.9f))
                        .border(1.dp, if (selected) CrimsonPulse else BorderSlate, RoundedCornerShape(8.dp))
                        .clickable { onLaunch() }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Quick Launch ${game.appName}",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "QUICK LAUNCH",
                        fontFamily = RajdhaniFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyGameLibraryCard(
    onOpenPinApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ObsidianPanel)
            .border(1.dp, BorderSlate, RoundedCornerShape(16.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_game_banner),
            contentDescription = "Console Banner",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianVoid.copy(alpha = 0.78f))
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.SportsEsports,
                contentDescription = "Empty Game Space",
                tint = CrimsonPulse,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "NO GAMES DETECTED IN CONSOLE",
                fontFamily = RajdhaniFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = TextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Install a game or pin any installed app from RAM & Whitelist to manage its clocks, FPS lock, and HUD.",
                fontFamily = SpaceGroteskFamily,
                fontSize = 13.sp,
                color = TextSecondary
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onOpenPinApps,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianVoid),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("pin_apps_empty_cta")
            ) {
                Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "PIN INSTALLED APPS",
                    fontFamily = RajdhaniFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun CompactToggleRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianPanel, RoundedCornerShape(8.dp))
            .border(1.dp, BorderSlate, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (checked) accentColor else TextMuted,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                fontFamily = SpaceGroteskFamily,
                fontSize = 12.sp,
                color = TextPrimary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = accentColor
            )
        )
    }
}

fun profileAccent(profile: PerformanceProfile): Color = when (profile) {
    PerformanceProfile.AUTO -> MatrixMint
    PerformanceProfile.HIGH -> ElectricCyan
    PerformanceProfile.MAX -> CrimsonPulse
}
