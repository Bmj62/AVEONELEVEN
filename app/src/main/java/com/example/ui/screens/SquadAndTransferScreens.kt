package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CareerSave
import com.example.model.Formation
import com.example.model.PlayerData
import com.example.model.PlayerPosition
import com.example.model.RoleGroup
import com.example.model.TransferListing
import com.example.ui.components.AttributeBar
import com.example.ui.components.OvrBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SquadManagementScreen(
    save: CareerSave,
    onBack: () -> Unit,
    onSelectFormation: (Formation) -> Unit,
    onSwapPlayers: (String, String) -> Unit,
    onTrainPlayer: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val starters = save.playerClub.startingPlayers()
    val bench = save.playerClub.benchPlayers()
    var selectedPlayerId by remember { mutableStateOf<String?>(null) }
    var inspectedPlayerId by remember { mutableStateOf(starters.firstOrNull()?.id) }

    val inspectedPlayer = save.playerClub.squad.firstOrNull { it.id == inspectedPlayerId }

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
            Text("SQUAD & TACTICS", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            Text(
                text = "${save.economy.coins} C",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(end = 8.dp)
            )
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Formation Chips
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Formation.entries.forEach { f ->
                        FilterChip(
                            selected = save.playerClub.formation == f,
                            onClick = { onSelectFormation(f) },
                            label = { Text(f.displayName) }
                        )
                    }
                }

                if (selectedPlayerId != null) {
                    val selName = save.playerClub.squad.firstOrNull { it.id == selectedPlayerId }?.name ?: "Player"
                    Text(
                        text = "Swap Mode: Tap another starter or bench player to swap with $selName",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                // Tactical 2D Pitch Formation View
                PitchFormationBoard(
                    formation = save.playerClub.formation,
                    starters = starters,
                    selectedSwapId = selectedPlayerId,
                    inspectedId = inspectedPlayerId,
                    onTapPlayer = { tappedId ->
                        inspectedPlayerId = tappedId
                        val currentSwap = selectedPlayerId
                        if (currentSwap == null) {
                            selectedPlayerId = tappedId
                        } else if (currentSwap == tappedId) {
                            selectedPlayerId = null
                        } else {
                            onSwapPlayers(currentSwap, tappedId)
                            selectedPlayerId = null
                        }
                    }
                )

                // Inspected Player Card
                if (inspectedPlayer != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OvrBadge(ovr = inspectedPlayer.overallRating)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "#${inspectedPlayer.shirtNumber} ${inspectedPlayer.name}",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        text = "${inspectedPlayer.position.code} • ${inspectedPlayer.nationality} • Age ${inspectedPlayer.age} • Pot ${inspectedPlayer.potential}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { onTrainPlayer(inspectedPlayer.id) },
                                    modifier = Modifier.testTag("train_player_button")
                                ) {
                                    Icon(Icons.Default.FitnessCenter, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("TRAIN")
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (inspectedPlayer.currentFitness / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    AttributeBar("SPD", inspectedPlayer.attributes.speed)
                                    AttributeBar("SHO", inspectedPlayer.attributes.shooting)
                                    AttributeBar("PAS", inspectedPlayer.attributes.passing)
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    AttributeBar("DRI", inspectedPlayer.attributes.dribbling)
                                    AttributeBar("TAC", inspectedPlayer.attributes.tackling)
                                    AttributeBar("GK", inspectedPlayer.attributes.goalkeeping)
                                }
                            }
                        }
                    }
                }

                Text("SUBSTITUTES BENCH (${bench.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                bench.forEach { sub ->
                    val isSelected = selectedPlayerId == sub.id
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                inspectedPlayerId = sub.id
                                val cur = selectedPlayerId
                                if (cur == null) {
                                    selectedPlayerId = sub.id
                                } else if (cur == sub.id) {
                                    selectedPlayerId = null
                                } else {
                                    onSwapPlayers(cur, sub.id)
                                    selectedPlayerId = null
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OvrBadge(ovr = sub.overallRating)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sub.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${sub.position.code} • Fitness ${sub.currentFitness.toInt()}% • Pot ${sub.potential}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Swap", tint = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PitchFormationBoard(
    formation: Formation,
    starters: List<PlayerData>,
    selectedSwapId: String?,
    inspectedId: String?,
    onTapPlayer: (String) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(310.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0E4429))
            .border(1.dp, Color(0xFF286E4A), RoundedCornerShape(18.dp))
    ) {
        val boardW = maxWidth
        val boardH = maxHeight

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            for (i in 0 until 8) {
                if (i % 2 == 0) {
                    drawRect(Color(0x14FFFFFF), topLeft = Offset(0f, i * h / 8f), size = Size(w, h / 8f))
                }
            }
            val lineColor = Color(0x70FFFFFF)
            drawRect(lineColor, topLeft = Offset(12f, 12f), size = Size(w - 24f, h - 24f), style = Stroke(3f))
            drawLine(lineColor, Offset(12f, h * 0.5f), Offset(w - 12f, h * 0.5f), strokeWidth = 3f)
            drawCircle(lineColor, radius = h * 0.12f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(3f))
        }

        val coords = formationBoardCoords(formation)
        starters.take(11).forEachIndexed { idx, player ->
            val (nx, ny) = coords.getOrElse(idx) { 0.5f to 0.5f }
            val slotPos = formation.slots.getOrElse(idx) { player.position }
            val isSwap = selectedSwapId == player.id
            val isInspected = inspectedId == player.id
            val tokenSize = 48.dp

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset(
                        x = boardW * nx - tokenSize / 2,
                        y = boardH * ny - tokenSize / 2
                    )
                    .size(width = 62.dp, height = 54.dp)
                    .clickable { onTapPlayer(player.id) }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isSwap -> MaterialTheme.colorScheme.secondary
                                isInspected -> MaterialTheme.colorScheme.primary
                                else -> Color(0xFF0F172A)
                            }
                        )
                        .border(
                            width = 2.dp,
                            color = if (isSwap || isInspected) Color.White else MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        )
                ) {
                    Text(
                        text = "${player.overallRating}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isSwap || isInspected) Color(0xFF070F1C) else Color.White
                    )
                }
                Text(
                    text = "${slotPos.code} ${player.name.substringAfterLast(' ')}",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color.White
                )
            }
        }
    }
}

private fun formationBoardCoords(formation: Formation): List<Pair<Float, Float>> {
    val coords = mutableListOf<Pair<Float, Float>>()
    val groups = formation.slots.withIndex().groupBy { it.value }
    formation.slots.forEachIndexed { idx, pos ->
        val list = groups[pos].orEmpty()
        val subIdx = list.indexOfFirst { it.index == idx }.coerceAtLeast(0)
        val count = list.size.coerceAtLeast(1)
        val xy = when (pos) {
            PlayerPosition.GK -> 0.5f to 0.90f
            PlayerPosition.LB -> 0.16f to 0.72f
            PlayerPosition.RB -> 0.84f to 0.72f
            PlayerPosition.CB -> {
                val x = when (count) {
                    1 -> 0.5f
                    2 -> if (subIdx == 0) 0.36f else 0.64f
                    else -> 0.25f + subIdx * 0.25f
                }
                x to 0.74f
            }
            PlayerPosition.CDM -> {
                val x = if (count == 1) 0.5f else if (subIdx == 0) 0.36f else 0.64f
                x to 0.56f
            }
            PlayerPosition.CM -> {
                val x = if (count == 1) 0.5f else if (subIdx == 0) 0.34f else 0.66f
                x to 0.44f
            }
            PlayerPosition.CAM -> 0.5f to 0.31f
            PlayerPosition.LW -> 0.17f to 0.26f
            PlayerPosition.RW -> 0.83f to 0.26f
            PlayerPosition.ST -> {
                val x = if (count == 1) 0.5f else if (subIdx == 0) 0.37f else 0.63f
                x to 0.13f
            }
        }
        coords.add(xy)
    }
    return coords
}

@Composable
fun TransferMarketScreen(
    save: CareerSave,
    onBack: () -> Unit,
    onBuyPlayer: (TransferListing) -> Unit,
    onSellPlayer: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    var filterGroup by remember { mutableStateOf<RoleGroup?>(null) }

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
            Text("TRANSFER MARKET", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            Text(
                text = "${save.economy.coins} C",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("SIGN PLAYERS") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("SELL SQUAD") })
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
                if (selectedTab == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = filterGroup == null, onClick = { filterGroup = null }, label = { Text("ALL") })
                        RoleGroup.entries.forEach { grp ->
                            FilterChip(
                                selected = filterGroup == grp,
                                onClick = { filterGroup = grp },
                                label = { Text(grp.name.take(3)) }
                            )
                        }
                    }

                    val filtered = save.transferMarket.listings.filter {
                        filterGroup == null || it.player.position.roleGroup == filterGroup
                    }
                    if (filtered.isEmpty()) {
                        Text(
                            text = "No scouted targets in this category. Complete a match to refresh scouts.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    filtered.forEach { listing ->
                        val canAfford = save.economy.coins >= listing.priceCoins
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
                                OvrBadge(ovr = listing.player.overallRating)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(listing.player.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${listing.player.position.code} • ${listing.player.nationality} • Age ${listing.player.age} • Pot ${listing.player.potential}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "From ${listing.sellerClub}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                Button(
                                    onClick = { onBuyPlayer(listing) },
                                    enabled = canAfford,
                                    modifier = Modifier.testTag("sign_player_${listing.player.shirtNumber}")
                                ) {
                                    Text("${listing.priceCoins} C")
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Only bench players can be sold. Minimum squad size: 12.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    save.playerClub.benchPlayers().forEach { player ->
                        val sellVal = (player.marketValueCoins * 0.78f).toInt()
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
                                OvrBadge(ovr = player.overallRating)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(player.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${player.position.code} • Age ${player.age} • OVR ${player.overallRating}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(onClick = { onSellPlayer(player.id) }) {
                                    Text("SELL +$sellVal C")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
