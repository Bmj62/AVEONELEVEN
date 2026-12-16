package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.match.PlayerAgent
import com.example.model.GameSettings
import com.example.model.MatchPhase
import com.example.model.MatchRewardResult
import com.example.model.MatchStats
import com.example.model.PlayerData
import com.example.renderer.FootballGLSurfaceView
import com.example.renderer.RenderSceneSnapshot
import com.example.ui.controls.FloatingVirtualJoystick
import com.example.ui.controls.MatchActionButton
import com.example.viewmodel.MatchHudUiState
import com.example.viewmodel.MatchRadarUiState

@Composable
fun MatchScreen(
    homeShortCode: String,
    awayShortCode: String,
    matchHud: MatchHudUiState,
    matchRadar: MatchRadarUiState,
    matchReward: MatchRewardResult?,
    isPaused: Boolean,
    settings: GameSettings,
    benchPlayers: List<PlayerData>,
    snapshotProvider: () -> RenderSceneSnapshot,
    playersProvider: () -> List<PlayerAgent>,
    onSimulationTick: (Float) -> Unit,
    onJoystickMove: (Float, Float, Boolean) -> Unit,
    onPassOrSwitch: (Float) -> Unit,
    onCrossOrSlide: (Float) -> Unit,
    onShootOrTackle: (Float, Float) -> Unit,
    onTogglePause: (Boolean) -> Unit,
    onResumeSecondHalf: () -> Unit,
    onTakePenalty: (Int) -> Unit,
    onSubstitute: (String, String) -> Unit,
    onExitMatch: () -> Unit
) {
    BackHandler {
        if (matchHud.phase == MatchPhase.FULL_TIME) {
            onExitMatch()
        } else {
            onTogglePause(!isPaused)
        }
    }

    var sprintActive by remember { mutableStateOf(false) }
    var lastJoyX by remember { mutableFloatStateOf(0f) }
    var lastJoyZ by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070F1C))
    ) {
        val isCompactPortrait = maxWidth < 520.dp

        // Full-Screen 3D OpenGL Match Viewport (isolated from HUD recompositions)
        FootballGLSurfaceView(
            modifier = Modifier.fillMaxSize(),
            snapshotProvider = snapshotProvider,
            onSimulationTick = onSimulationTick
        )

        // Safe-area HUD & Controls Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(10.dp)
        ) {
            // Top Broadcast Scorebug + Mini Radar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Scorebug
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC0A1424)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("match_scorebug")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(homeShortCode, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "${matchHud.homeScore} - ${matchHud.awayScore}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(awayShortCode, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${matchHud.matchMinute}'",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF070F1C)
                            )
                        }
                    }
                }

                // Mini Tactical Radar (throttled ~12Hz via matchRadar)
                TacticalMiniRadar(
                    radar = matchRadar,
                    modifier = Modifier.size(
                        width = if (isCompactPortrait) 104.dp else 140.dp,
                        height = if (isCompactPortrait) 64.dp else 84.dp
                    )
                )

                IconButton(
                    onClick = { onTogglePause(true) },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC0A1424))
                        .testTag("match_pause_button")
                ) {
                    Icon(Icons.Default.Pause, contentDescription = "Pause Match", tint = Color.White)
                }
            }

            // Commentary & Event Banner
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
            ) {
                AnimatedVisibility(visible = matchHud.bannerVisible) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondary)
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = matchHud.bannerText,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color(0xFF070F1C)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xAA070F1C))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = matchHud.commentaryText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }

            // Active Controlled Player Stamina Indicator
            if (matchRadar.controlledPlayerName.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xBB070F1C))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = matchRadar.controlledPlayerName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                    LinearProgressIndicator(
                        progress = { (matchRadar.controlledPlayerStamina / 100f).coerceIn(0f, 1f) },
                        color = if (matchRadar.controlledPlayerStamina > 35f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .width(72.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            // Mobile Dual-Thumb Controls (active during open play)
            if (matchHud.phase != MatchPhase.HALF_TIME &&
                matchHud.phase != MatchPhase.FULL_TIME &&
                matchHud.phase != MatchPhase.PENALTY_SHOOTOUT
            ) {
                // Left Thumb: Floating Virtual Joystick + Sprint Toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(width = 185.dp, height = 185.dp)
                ) {
                    FloatingVirtualJoystick(
                        sensitivity = settings.joystickSensitivity,
                        onVectorChanged = { jx, jz ->
                            lastJoyX = jx
                            lastJoyZ = jz
                            onJoystickMove(jx, jz, sprintActive)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (sprintActive) MaterialTheme.colorScheme.secondary else Color(0x990A1424))
                            .border(1.5.dp, Color.White, CircleShape)
                            .clickable {
                                sprintActive = !sprintActive
                                onJoystickMove(lastJoyX, lastJoyZ, sprintActive)
                            }
                            .testTag("sprint_toggle_button")
                    ) {
                        Text(
                            text = "SPRINT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (sprintActive) Color(0xFF070F1C) else Color.White
                        )
                    }
                }

                // Right Thumb: 3 Context-Sensitive Action Buttons
                val btnSize = (58f * settings.buttonScale).dp
                val controlledHasBall = matchRadar.controlledHasBall
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 12.dp, end = 4.dp)
                ) {
                    MatchActionButton(
                        label = if (controlledHasBall) "PASS" else "SWITCH",
                        accentColor = MaterialTheme.colorScheme.primary,
                        sizeDp = btnSize,
                        hapticsEnabled = settings.hapticsEnabled,
                        testTagName = "action_pass_switch_button",
                        onTrigger = { power, _ -> onPassOrSwitch(power) }
                    )
                    MatchActionButton(
                        label = if (controlledHasBall) "CROSS" else "SLIDE",
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        sizeDp = btnSize,
                        hapticsEnabled = settings.hapticsEnabled,
                        testTagName = "action_cross_slide_button",
                        onTrigger = { power, _ -> onCrossOrSlide(power) }
                    )
                    MatchActionButton(
                        label = if (controlledHasBall) "SHOOT" else "PRESS",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        sizeDp = (btnSize.value + 6f).dp,
                        hapticsEnabled = settings.hapticsEnabled,
                        testTagName = "action_shoot_press_button",
                        onTrigger = { power, curve -> onShootOrTackle(power, curve) }
                    )
                }
            }
        }

        // Half-Time Overlay
        if (matchHud.phase == MatchPhase.HALF_TIME && !isPaused) {
            MatchOverlayCard(title = "HALF-TIME • ${matchHud.homeScore} - ${matchHud.awayScore}") {
                MatchStatsSummary(matchHud.stats)
                Button(
                    onClick = onResumeSecondHalf,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("resume_second_half_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("START SECOND HALF")
                }
            }
        }

        // Penalty Shootout Overlay
        if (matchHud.phase == MatchPhase.PENALTY_SHOOTOUT) {
            MatchOverlayCard(title = "PENALTY SHOOTOUT (${matchHud.penaltyHomeScore} - ${matchHud.penaltyAwayScore})") {
                Text(
                    text = "Round ${matchHud.penaltyRound + 1}: Choose your kick placement",
                    style = MaterialTheme.typography.bodyLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("LEFT" to 0, "CENTER" to 1, "RIGHT" to 2).forEach { (label, dir) ->
                        Button(
                            onClick = { onTakePenalty(dir) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }

        // Pause & Substitutions Overlay
        if (isPaused && matchHud.phase != MatchPhase.FULL_TIME) {
            val activeStarters = remember(isPaused, matchHud.phase) {
                playersProvider().filter { it.isHome && !it.sentOff }
            }
            var selectedOutId by remember(isPaused) { mutableStateOf(activeStarters.lastOrNull()?.id) }

            MatchOverlayCard(title = "MATCH PAUSED") {
                MatchStatsSummary(matchHud.stats)
                if (benchPlayers.isNotEmpty() && activeStarters.isNotEmpty()) {
                    Text("QUICK SUBSTITUTION", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    val outPlayer = activeStarters.firstOrNull { it.id == selectedOutId } ?: activeStarters.last()
                    Text("Tap bench player to replace ${outPlayer.data.name}:", style = MaterialTheme.typography.bodyMedium)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        benchPlayers.forEach { sub ->
                            OutlinedButton(
                                onClick = {
                                    onSubstitute(outPlayer.id, sub.id)
                                    onTogglePause(false)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("SUB IN: ${sub.name} (${sub.position.code} ${sub.overallRating})")
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onExitMatch, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("FORFEIT")
                    }
                    Button(onClick = { onTogglePause(false) }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("RESUME")
                    }
                }
            }
        }

        // Full-Time Results & Rewards Breakdown
        if (matchHud.phase == MatchPhase.FULL_TIME) {
            MatchOverlayCard(title = "FULL-TIME • $homeShortCode ${matchHud.homeScore} - ${matchHud.awayScore} $awayShortCode") {
                MatchStatsSummary(matchHud.stats)
                if (matchReward != null && matchReward.totalCoinsAwarded > 0) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("MATCH REWARDS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            Text("Match Fee: +${matchReward.baseCompletionCoins} | Result Bonus: +${matchReward.winBonusCoins}", style = MaterialTheme.typography.bodyMedium)
                            Text("Goals: +${matchReward.goalBonusCoins} | Clean Sheet: +${matchReward.cleanSheetBonusCoins} | Stadium: +${matchReward.stadiumIncomeCoins}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "TOTAL EARNED: +${matchReward.totalCoinsAwarded} COINS (x${matchReward.difficultyMultiplier})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            matchReward.promotedTo?.let {
                                Text("PROMOTED TO ${it.displayName.uppercase()}!", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            }
                            matchReward.trophyWon?.let {
                                Text("TROPHY WON: ${it.title.uppercase()}!", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
                Button(
                    onClick = onExitMatch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("fulltime_continue_button")
                ) {
                    Text("CONTINUE")
                }
            }
        }
    }
}

@Composable
private fun TacticalMiniRadar(radar: MatchRadarUiState, modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xBB0B2C1B))
            .border(1.dp, Color(0x88FFFFFF), RoundedCornerShape(8.dp))
    ) {
        val w = size.width
        val h = size.height
        drawLine(Color(0x55FFFFFF), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 1.5f)
        drawCircle(Color(0x55FFFFFF), radius = h * 0.18f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(1.5f))

        val dots = radar.dots
        for (i in dots.indices) {
            val d = dots[i]
            val c = when (d.kind) {
                0 -> Color(0xFF38BDF8)
                1 -> Color(0xFF10B981)
                else -> Color(0xFFF59E0B)
            }
            drawCircle(c, radius = if (d.kind == 0) 4.2f else 3f, center = Offset(d.nx * w, d.nz * h))
        }
        drawCircle(Color.White, radius = 3.5f, center = Offset(radar.ballNx * w, radar.ballNz * h))
    }
}

@Composable
private fun MatchOverlayCard(title: String, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA070F1C))
            .padding(20.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                content()
            }
        }
    }
}

@Composable
private fun MatchStatsSummary(st: MatchStats) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        StatRow("Possession", "${st.homePossessionPercent}%", "${100 - st.homePossessionPercent}%")
        StatRow("Shots (On Target)", "${st.homeShots} (${st.homeShotsOnTarget})", "${st.awayShots} (${st.awayShotsOnTarget})")
        StatRow("Passes", "${st.homePasses}", "${st.awayPasses}")
        StatRow("Tackles / Offsides", "${st.homeTackles} / ${st.homeOffsides}", "${st.awayTackles} / ${st.awayOffsides}")
    }
}

@Composable
private fun StatRow(label: String, left: String, right: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(left, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(right, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
    }
}
