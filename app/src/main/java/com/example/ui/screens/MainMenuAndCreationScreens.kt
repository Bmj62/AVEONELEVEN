package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Stadium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BadgeIcon
import com.example.model.BadgeShape
import com.example.model.CareerSave
import com.example.model.ClubIdentity
import com.example.model.KitDesign
import com.example.model.KitPattern
import com.example.ui.components.ClubBadgeView
import com.example.ui.components.KitPreviewView
import kotlin.random.Random

@Composable
fun MainMenuScreen(
    careerSave: CareerSave?,
    onContinueCareer: () -> Unit,
    onNewCareer: () -> Unit,
    onQuickMatch: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Stadium Hero Art Background
        Image(
            painter = painterResource(id = R.drawable.img_stadium_hero),
            contentDescription = "Stadium floodlights backdrop",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xAA070F1C),
                        0.32f to Color(0xCC070F1C),
                        0.55f to MaterialTheme.colorScheme.background
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "AVEON ELEVEN",
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "OFFLINE 3D FOOTBALL CAREER",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                            .testTag("menu_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(64.dp))

                if (careerSave != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                ClubBadgeView(identity = careerSave.playerClub.identity, size = 56.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = careerSave.playerClub.identity.clubName,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${careerSave.league.division.displayName} • Season ${careerSave.league.seasonNumber}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${careerSave.playerClub.teamOvr} OVR",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = "${careerSave.economy.coins} Coins",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Button(
                                onClick = onContinueCareer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("continue_career_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("CONTINUE CAREER", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }

                Button(
                    onClick = onNewCareer,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (careerSave == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (careerSave == null) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("new_career_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Stadium, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (careerSave == null) "CREATE CLUB & START CAREER" else "START NEW CLUB CAREER",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                OutlinedButton(
                    onClick = onQuickMatch,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("quick_match_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.SportsSoccer, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(10.dp))
                    Text("QUICK 3D EXHIBITION MATCH", style = MaterialTheme.typography.titleMedium)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "OFFLINE-FIRST 3D ENGINE",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "Full 11v11 OpenGL 3D matches, Magnus-curve ball physics, offside & VAR lines, 4 league divisions, knockout cup, transfer market, and modular 3D stadium upgrades — 100% playable offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClubCreationScreen(
    onBack: () -> Unit,
    onCreateClub: (ClubIdentity, String) -> Unit
) {
    BackHandler(onBack = onBack)

    val palette = remember {
        listOf(
            0xFF10B981L, 0xFF2563EBL, 0xFFDC2626L, 0xFFF59E0BL,
            0xFF7C3AEDL, 0xFF0891B2L, 0xFF0F172AL, 0xFFFFFFFFL
        )
    }

    var clubName by remember { mutableStateOf("Aveon Athletic") }
    var shortCode by remember { mutableStateOf("AVE") }
    var stadiumName by remember { mutableStateOf("Aveon Park") }
    var badgeShape by remember { mutableStateOf(BadgeShape.SHIELD) }
    var badgeIcon by remember { mutableStateOf(BadgeIcon.CROWN) }
    var homePrimaryIdx by remember { mutableIntStateOf(0) }
    var homeSecondaryIdx by remember { mutableIntStateOf(7) }
    var homePattern by remember { mutableStateOf(KitPattern.VERTICAL_STRIPES) }
    var awayPrimaryIdx by remember { mutableIntStateOf(6) }
    var awaySecondaryIdx by remember { mutableIntStateOf(3) }
    var awayPattern by remember { mutableStateOf(KitPattern.DIAGONAL_SASH) }

    val identity = ClubIdentity(
        clubName = clubName,
        shortCode = shortCode,
        badgeShape = badgeShape,
        badgeIcon = badgeIcon,
        badgePrimaryHex = palette[homePrimaryIdx],
        badgeSecondaryHex = palette[homeSecondaryIdx],
        homeKit = KitDesign(
            primaryColorHex = palette[homePrimaryIdx],
            secondaryColorHex = palette[homeSecondaryIdx],
            accentColorHex = 0xFFF59E0BL,
            pattern = homePattern
        ),
        awayKit = KitDesign(
            primaryColorHex = palette[awayPrimaryIdx],
            secondaryColorHex = palette[awaySecondaryIdx],
            accentColorHex = 0xFF38BDF8L,
            pattern = awayPattern
        )
    )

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
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("CLUB CREATION", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            IconButton(
                onClick = {
                    val rng = Random(System.currentTimeMillis())
                    badgeShape = BadgeShape.entries[rng.nextInt(BadgeShape.entries.size)]
                    badgeIcon = BadgeIcon.entries[rng.nextInt(BadgeIcon.entries.size)]
                    homePrimaryIdx = rng.nextInt(0, 6)
                    homePattern = KitPattern.entries[rng.nextInt(KitPattern.entries.size)]
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Default.Casino, contentDescription = "Randomize Crest & Kit", tint = MaterialTheme.colorScheme.secondary)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live Preview Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ClubBadgeView(identity = identity, size = 76.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(identity.validated().shortCode, style = MaterialTheme.typography.labelLarge)
                        }
                        KitPreviewView(kit = identity.homeKit, label = "HOME KIT", size = 76.dp)
                        KitPreviewView(kit = identity.awayKit, label = "AWAY KIT", size = 76.dp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = clubName,
                        onValueChange = { clubName = it.take(22) },
                        label = { Text("Club Name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.68f)
                            .testTag("club_name_input")
                    )
                    OutlinedTextField(
                        value = shortCode,
                        onValueChange = { shortCode = it.uppercase().take(3) },
                        label = { Text("Tag") },
                        singleLine = true,
                        modifier = Modifier.weight(0.32f)
                    )
                }

                OutlinedTextField(
                    value = stadiumName,
                    onValueChange = { stadiumName = it.take(26) },
                    label = { Text("Home Stadium Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("BADGE SHAPE & EMBLEM", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BadgeShape.entries.forEach { shape ->
                        FilterChip(
                            selected = badgeShape == shape,
                            onClick = { badgeShape = shape },
                            label = { Text(shape.displayName) }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BadgeIcon.entries.forEach { icon ->
                        FilterChip(
                            selected = badgeIcon == icon,
                            onClick = { badgeIcon = icon },
                            label = { Text(icon.displayName) }
                        )
                    }
                }

                Text("HOME KIT COLORS & PATTERN", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                ColorSwatchRow(palette, homePrimaryIdx) { homePrimaryIdx = it }
                ColorSwatchRow(palette, homeSecondaryIdx) { homeSecondaryIdx = it }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KitPattern.entries.forEach { p ->
                        FilterChip(
                            selected = homePattern == p,
                            onClick = { homePattern = p },
                            label = { Text(p.displayName) }
                        )
                    }
                }

                Text("AWAY KIT COLORS & PATTERN", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                ColorSwatchRow(palette, awayPrimaryIdx) { awayPrimaryIdx = it }
                ColorSwatchRow(palette, awaySecondaryIdx) { awaySecondaryIdx = it }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KitPattern.entries.forEach { p ->
                        FilterChip(
                            selected = awayPattern == p,
                            onClick = { awayPattern = p },
                            label = { Text(p.displayName) }
                        )
                    }
                }

                Button(
                    onClick = { onCreateClub(identity.validated(), stadiumName) },
                    enabled = clubName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("confirm_create_club_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("FOUND CLUB & ENTER ACADEMY DIVISION", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    palette: List<Long>,
    selectedIdx: Int,
    onSelect: (Int) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        palette.forEachIndexed { idx, hex ->
            val selected = idx == selectedIdx
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .clickable { onSelect(idx) }
            )
        }
    }
}
