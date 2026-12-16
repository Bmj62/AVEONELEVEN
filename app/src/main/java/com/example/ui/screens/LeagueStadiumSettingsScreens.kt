package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AIDifficulty
import com.example.core.GraphicsPreset
import com.example.model.CareerSave
import com.example.model.Division
import com.example.model.GameSettings
import com.example.model.StadiumSection
import com.example.renderer.FootballGLSurfaceView
import com.example.renderer.RenderSceneSnapshot

@Composable
fun LeagueCupScreen(
    save: CareerSave,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var tab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("COMPETITIONS", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            Text(
                text = "SEASON ${save.league.seasonNumber}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("LEAGUE TABLE") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("KNOCKOUT CUP") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("TROPHIES (${save.trophies.size})") })
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (tab) {
                    0 -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(save.league.division.displayName.uppercase(), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Top 2 promote (requires ${save.league.division.requiredStadiumCapacity} stadium seats; yours: ${save.stadium.seatingCapacity}).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Division.entries.forEach { d ->
                                        val active = d == save.league.division
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "D${d.level}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Table Header
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text("#", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(24.dp))
                                    Text("CLUB", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                    Text("P", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(28.dp))
                                    Text("W", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(28.dp))
                                    Text("GD", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(34.dp))
                                    Text("PTS", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(34.dp))
                                }
                                save.league.standings.forEachIndexed { idx, row ->
                                    val isUser = row.teamId == save.playerClub.id
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
                                            .padding(vertical = 6.dp, horizontal = 4.dp)
                                    ) {
                                        Text("${idx + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(24.dp))
                                        Text(
                                            text = row.teamName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isUser) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text("${row.played}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(28.dp))
                                        Text("${row.won}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(28.dp))
                                        Text("${row.goalDifference}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(34.dp))
                                        Text("${row.points}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.width(34.dp))
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(save.tournament.cupName.uppercase(), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.secondary)
                                Text(
                                    text = when {
                                        save.tournament.isEliminated -> "Eliminated this season — win matches to reset next season."
                                        save.tournament.isCompleted -> "Tournament Champion!"
                                        else -> "Current Stage: ${save.tournament.currentStage.displayName}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        save.tournament.matches.forEach { m ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.stage.displayName.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text("${m.homeTeamName} vs ${m.awayTeamName}", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        text = if (m.homeGoals != null && m.awayGoals != null) "${m.homeGoals} - ${m.awayGoals}" else "UPCOMING",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(16.dp))
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_trophy_banner),
                                contentDescription = "Championship trophy banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC070F1C))))
                                    .padding(16.dp),
                                contentAlignment = Alignment.BottomStart
                            ) {
                                Text("CLUB TROPHY CABINET (${save.trophies.size})", style = MaterialTheme.typography.headlineMedium)
                            }
                        }
                        if (save.trophies.isEmpty()) {
                            Text(
                                text = "Win a League title or the Aveon Challenge Cup to lift your first silverware.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            save.trophies.forEach { t ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(32.dp))
                                        Column {
                                            Text(t.title, style = MaterialTheme.typography.titleMedium)
                                            Text("Season ${t.season} • ${t.division}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StadiumUpgradeScreen(
    save: CareerSave,
    graphicsPreset: GraphicsPreset,
    onBack: () -> Unit,
    onUpgradeSection: (StadiumSection) -> Unit
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(save.stadium.stadiumName.uppercase(), style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "${save.stadium.seatingCapacity} Seats • +${save.stadium.matchIncomeBonusCoins} Coins/Match",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "${save.economy.coins} C",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        // Live 3D OpenGL Orbiting Stadium Preview reflecting upgrades in real time!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        ) {
            FootballGLSurfaceView(
                modifier = Modifier.fillMaxSize(),
                snapshotProvider = {
                    RenderSceneSnapshot(
                        stadium = save.stadium,
                        graphicsPreset = graphicsPreset,
                        stadiumPreviewMode = true
                    )
                }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xAA070F1C))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("LIVE 3D STADIUM PREVIEW • LV ${save.stadium.overallLevel}", style = MaterialTheme.typography.labelSmall)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StadiumSection.entries.forEach { section ->
                    val curLv = save.stadium.levelOf(section)
                    val isMax = curLv >= section.maxLevel
                    val cost = save.stadium.upgradeCost(section)
                    val canAfford = save.economy.coins >= cost

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${section.displayName} (Lv $curLv/${section.maxLevel})", style = MaterialTheme.typography.titleMedium)
                                LinearProgressIndicator(
                                    progress = { (curLv.toFloat() / section.maxLevel).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                            Button(
                                onClick = { onUpgradeSection(section) },
                                enabled = !isMax && canAfford,
                                modifier = Modifier.testTag("upgrade_${section.name.lowercase()}")
                            ) {
                                Icon(Icons.Default.Upgrade, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isMax) "MAX" else "$cost C")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: GameSettings,
    hasCareer: Boolean,
    onBack: () -> Unit,
    onUpdateSettings: (GameSettings) -> Unit,
    onResetCareer: () -> Unit
) {
    BackHandler(onBack = onBack)
    var showResetConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("GAME SETTINGS", style = MaterialTheme.typography.headlineLarge)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("AI DIFFICULTY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AIDifficulty.entries.forEach { diff ->
                        FilterChip(
                            selected = settings.difficulty == diff,
                            onClick = { onUpdateSettings(settings.copy(difficulty = diff)) },
                            label = { Text(diff.displayName.take(4)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("3D GRAPHICS QUALITY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    GraphicsPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.graphicsPreset == preset,
                            onClick = { onUpdateSettings(settings.copy(graphicsPreset = preset)) },
                            label = { Text(preset.name) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Joystick Sensitivity: ${"%.2f".format(settings.joystickSensitivity)}x", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = settings.joystickSensitivity,
                            onValueChange = { onUpdateSettings(settings.copy(joystickSensitivity = it)) },
                            valueRange = 0.6f..1.6f
                        )

                        Text("Control Button Scale: ${"%.2f".format(settings.buttonScale)}x", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = settings.buttonScale,
                            onValueChange = { onUpdateSettings(settings.copy(buttonScale = it)) },
                            valueRange = 0.8f..1.3f
                        )

                        Text("Match Half Length: ${settings.matchHalfMinutes} min", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 2, 3).forEach { mins ->
                                FilterChip(
                                    selected = settings.matchHalfMinutes == mins,
                                    onClick = { onUpdateSettings(settings.copy(matchHalfMinutes = mins)) },
                                    label = { Text("$mins min") }
                                )
                            }
                        }

                        SettingSwitchRow("Sound Effects", settings.soundEnabled) {
                            onUpdateSettings(settings.copy(soundEnabled = it))
                        }
                        SettingSwitchRow("Haptic Feedback", settings.hapticsEnabled) {
                            onUpdateSettings(settings.copy(hapticsEnabled = it))
                        }
                        SettingSwitchRow("Show Offside Replay Line", settings.showOffsideLine) {
                            onUpdateSettings(settings.copy(showOffsideLine = it))
                        }
                    }
                }

                if (hasCareer) {
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    ) {
                        Text("DELETE CAREER SAVE")
                    }
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Delete Career Save?") },
            text = { Text("This permanently deletes your offline club, squad, coins, and stadium progress.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetCareer()
                }) {
                    Text("DELETE", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("CANCEL")
                }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
