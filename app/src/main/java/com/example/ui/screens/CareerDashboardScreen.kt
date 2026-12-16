package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Stadium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CareerSave
import com.example.save.MatchRecordEntity
import com.example.ui.components.ClubBadgeView
import com.example.ui.components.OvrBadge

@Composable
fun CareerDashboardScreen(
    save: CareerSave,
    recentMatches: List<MatchRecordEntity>,
    onBackToMenu: () -> Unit,
    onPlayLeagueMatch: () -> Unit,
    onPlayCupMatch: () -> Unit,
    onOpenSquad: () -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenLeagueCup: () -> Unit,
    onOpenStadium: () -> Unit,
    onRecoverSquad: () -> Unit,
    onOpenSettings: () -> Unit
) {
    BackHandler(onBack = onBackToMenu)

    val nextLeagueFixture = save.league.fixtures.firstOrNull {
        it.matchday == save.league.currentMatchday && !it.isPlayed &&
            (it.homeTeamId == save.playerClub.id || it.awayTeamId == save.playerClub.id)
    }
    val nextCupMatch = if (!save.tournament.isEliminated && !save.tournament.isCompleted) {
        save.tournament.matches.firstOrNull {
            it.stage == save.tournament.currentStage && it.winnerTeamId == null &&
                (it.homeTeamId == save.playerClub.id || it.awayTeamId == save.playerClub.id)
        }
    } else null

    val rank = save.league.standings.indexOfFirst { it.teamId == save.playerClub.id } + 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top Club Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            IconButton(onClick = onBackToMenu, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Main Menu")
            }
            ClubBadgeView(identity = save.playerClub.identity, size = 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = save.playerClub.identity.clubName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${save.league.division.displayName} • Pos #$rank • S${save.league.seasonNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 6.dp)) {
                Text(
                    text = "${save.economy.coins} COINS",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "CAP ${save.stadium.seatingCapacity}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Next Match Spotlight Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NEXT LEAGUE MATCH • MD ${save.league.currentMatchday}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OvrBadge(ovr = save.playerClub.teamOvr)
                        }
                        if (nextLeagueFixture != null) {
                            val oppName = if (nextLeagueFixture.homeTeamId == save.playerClub.id) {
                                nextLeagueFixture.awayTeamName
                            } else nextLeagueFixture.homeTeamName
                            Text(
                                text = "${save.playerClub.identity.clubName}  vs  $oppName",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Stadium Bonus: +${save.stadium.matchIncomeBonusCoins} Coins • Formation ${save.playerClub.formation.displayName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onPlayLeagueMatch,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("play_league_match_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("KICK OFF LEAGUE MATCH", style = MaterialTheme.typography.titleMedium)
                            }
                        }

                        if (nextCupMatch != null) {
                            val cupOpp = if (nextCupMatch.homeTeamId == save.playerClub.id) {
                                nextCupMatch.awayTeamName
                            } else nextCupMatch.homeTeamName
                            OutlinedButton(
                                onClick = onPlayCupMatch,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("play_cup_match_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.secondary)
                            ) {
                                Icon(Icons.Default.EmojiEvents, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("CUP ${save.tournament.currentStage.displayName.uppercase()} vs $cupOpp")
                            }
                        }
                    }
                }

                // Career Management Grid
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    DashboardTile(
                        title = "SQUAD & TACTICS",
                        subtitle = "${save.playerClub.formation.displayName} • ${save.playerClub.squad.size} Players",
                        icon = Icons.Default.Groups,
                        accent = MaterialTheme.colorScheme.primary,
                        tag = "nav_squad_tile",
                        onClick = onOpenSquad,
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTile(
                        title = "TRANSFERS",
                        subtitle = "${save.transferMarket.listings.size} Scouted Targets",
                        icon = Icons.Default.ShoppingCart,
                        accent = MaterialTheme.colorScheme.secondary,
                        tag = "nav_transfers_tile",
                        onClick = onOpenTransfers,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    DashboardTile(
                        title = "LEAGUE & CUP",
                        subtitle = "${save.trophies.size} Trophies • Rank #$rank",
                        icon = Icons.Default.EmojiEvents,
                        accent = MaterialTheme.colorScheme.tertiary,
                        tag = "nav_league_tile",
                        onClick = onOpenLeagueCup,
                        modifier = Modifier.weight(1f)
                    )
                    DashboardTile(
                        title = "3D STADIUM",
                        subtitle = "Lv ${save.stadium.overallLevel} • ${save.stadium.seatingCapacity} Seats",
                        icon = Icons.Default.Stadium,
                        accent = MaterialTheme.colorScheme.primary,
                        tag = "nav_stadium_tile",
                        onClick = onOpenStadium,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Quick Squad Recovery Action
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRecoverSquad)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Default.Healing, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("SQUAD RECOVERY SESSION", style = MaterialTheme.typography.titleMedium)
                                Text("Restore 100% fitness for all players", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text("180 COINS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    }
                }

                if (recentMatches.isNotEmpty()) {
                    Text("RECENT RESULTS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    recentMatches.take(4).forEach { rec ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rec.homeClub} ${rec.homeScore} - ${rec.awayScore} ${rec.awayClub}", style = MaterialTheme.typography.titleMedium)
                                    Text(rec.competition, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("+${rec.coinsEarned} C", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .height(114.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f))
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
