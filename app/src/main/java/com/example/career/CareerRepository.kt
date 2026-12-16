package com.example.career

import com.example.core.AIDifficulty
import com.example.model.CareerSave
import com.example.model.ClubIdentity
import com.example.model.CupMatch
import com.example.model.CupStage
import com.example.model.Division
import com.example.model.EconomyData
import com.example.model.Fixture
import com.example.model.Formation
import com.example.model.LeagueData
import com.example.model.LeagueStanding
import com.example.model.MatchRewardResult
import com.example.model.PlayerData
import com.example.model.PlayerPosition
import com.example.model.RoleGroup
import com.example.model.StadiumData
import com.example.model.StadiumSection
import com.example.model.TeamData
import com.example.model.TournamentData
import com.example.model.TransferListing
import com.example.model.TransferMarketData
import com.example.model.TrophyRecord
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

sealed class CareerTransactionResult {
    data class Success(val updatedSave: CareerSave, val message: String) : CareerTransactionResult()
    data class Failure(val reason: String) : CareerTransactionResult()
}

/**
 * Pure offline Career Mode engine handling club creation, squad management,
 * player development, transfer market, stadium upgrades, 4-division leagues,
 * knockout cup progression, and duplicate-safe match rewards.
 */
object CareerRepository {

    fun createNewCareer(
        identity: ClubIdentity,
        stadiumName: String = "${identity.validated().clubName} Arena",
        seed: Long = System.currentTimeMillis()
    ): CareerSave {
        val validIdentity = identity.validated()
        val squad = SquadGenerator.generateStartingSquad(seed)
        val playerClub = TeamData(
            id = "player_club",
            identity = validIdentity,
            formation = Formation.F_4_3_3,
            squad = squad,
            startingIds = squad.take(11).map { it.id },
            benchIds = squad.drop(11).map { it.id }
        )

        val division = Division.ACADEMY
        val league = buildLeagueForSeason(playerClub, division, seasonNumber = 1, seed = seed)
        val cup = buildKnockoutCup(playerClub, league.opponents)
        val market = TransferMarketData(
            refreshSeed = seed,
            listings = SquadGenerator.generateTransferListings(division, seed)
        )

        return CareerSave(
            careerId = UUID.randomUUID().toString(),
            playerClub = playerClub,
            stadium = StadiumData(stadiumName = stadiumName.ifBlank { "${validIdentity.clubName} Arena" }),
            economy = EconomyData(coins = 2500, gems = 15, totalCoinsEarned = 2500),
            league = league,
            tournament = cup,
            transferMarket = market
        )
    }

    fun buildLeagueForSeason(
        playerClub: TeamData,
        division: Division,
        seasonNumber: Int,
        seed: Long
    ): LeagueData {
        val opponents = SquadGenerator.generateOpponentClubs(division, seed + seasonNumber * 31L)
        val allTeams = listOf(playerClub) + opponents

        val standings = allTeams.map { team ->
            LeagueStanding(
                teamId = team.id,
                teamName = team.identity.clubName,
                shortCode = team.identity.shortCode,
                ovr = team.teamOvr
            )
        }

        // Round-robin 7 matchdays (each club plays 7 matches per season for crisp progression)
        val fixtures = generateRoundRobinFixtures(allTeams)
        return LeagueData(
            seasonNumber = seasonNumber,
            division = division,
            currentMatchday = 1,
            standings = standings,
            fixtures = fixtures,
            opponents = opponents
        )
    }

    private fun generateRoundRobinFixtures(teams: List<TeamData>): List<Fixture> {
        val list = teams.toMutableList()
        val n = list.size
        val fixtures = mutableListOf<Fixture>()
        val rotating = list.drop(1).toMutableList()

        for (round in 1 until n) {
            val paired = mutableListOf<Pair<TeamData, TeamData>>()
            paired.add(list[0] to rotating.last())
            for (i in 0 until (n / 2 - 1)) {
                paired.add(rotating[i] to rotating[rotating.size - 2 - i])
            }
            for ((idx, pair) in paired.withIndex()) {
                val swapHome = (round + idx) % 2 == 1
                val home = if (swapHome) pair.second else pair.first
                val away = if (swapHome) pair.first else pair.second
                fixtures.add(
                    Fixture(
                        matchday = round,
                        homeTeamId = home.id,
                        homeTeamName = home.identity.clubName,
                        awayTeamId = away.id,
                        awayTeamName = away.identity.clubName
                    )
                )
            }
            val last = rotating.removeAt(rotating.lastIndex)
            rotating.add(0, last)
        }
        return fixtures
    }

    fun buildKnockoutCup(playerClub: TeamData, opponents: List<TeamData>): TournamentData {
        val pool = (listOf(playerClub) + opponents.take(7))
        val qfMatches = listOf(
            CupMatch(stage = CupStage.QUARTER_FINAL, homeTeamId = pool[0].id, homeTeamName = pool[0].identity.clubName, awayTeamId = pool[7].id, awayTeamName = pool[7].identity.clubName),
            CupMatch(stage = CupStage.QUARTER_FINAL, homeTeamId = pool[1].id, homeTeamName = pool[1].identity.clubName, awayTeamId = pool[6].id, awayTeamName = pool[6].identity.clubName),
            CupMatch(stage = CupStage.QUARTER_FINAL, homeTeamId = pool[2].id, homeTeamName = pool[2].identity.clubName, awayTeamId = pool[5].id, awayTeamName = pool[5].identity.clubName),
            CupMatch(stage = CupStage.QUARTER_FINAL, homeTeamId = pool[3].id, homeTeamName = pool[3].identity.clubName, awayTeamId = pool[4].id, awayTeamName = pool[4].identity.clubName)
        )
        return TournamentData(currentStage = CupStage.QUARTER_FINAL, matches = qfMatches)
    }

    fun setFormation(save: CareerSave, formation: Formation): CareerSave {
        return save.copy(playerClub = save.playerClub.copy(formation = formation))
    }

    fun swapPlayers(save: CareerSave, playerIdA: String, playerIdB: String): CareerSave {
        if (playerIdA == playerIdB) return save
        val club = save.playerClub
        val starters = club.startingIds.toMutableList()
        val bench = club.benchIds.toMutableList()

        val idxStartA = starters.indexOf(playerIdA)
        val idxStartB = starters.indexOf(playerIdB)
        val idxBenchA = bench.indexOf(playerIdA)
        val idxBenchB = bench.indexOf(playerIdB)

        when {
            idxStartA >= 0 && idxStartB >= 0 -> {
                starters[idxStartA] = playerIdB
                starters[idxStartB] = playerIdA
            }
            idxStartA >= 0 && idxBenchB >= 0 -> {
                starters[idxStartA] = playerIdB
                bench[idxBenchB] = playerIdA
            }
            idxBenchA >= 0 && idxStartB >= 0 -> {
                bench[idxBenchA] = playerIdB
                starters[idxStartB] = playerIdA
            }
            idxBenchA >= 0 && idxBenchB >= 0 -> {
                bench[idxBenchA] = playerIdB
                bench[idxBenchB] = playerIdA
            }
        }
        return save.copy(playerClub = club.copy(startingIds = starters, benchIds = bench))
    }

    fun trainPlayer(save: CareerSave, playerId: String): CareerTransactionResult {
        val player = save.playerClub.squad.firstOrNull { it.id == playerId }
            ?: return CareerTransactionResult.Failure("Player not found in squad.")
        if (player.overallRating >= player.potential) {
            return CareerTransactionResult.Failure("${player.name} has already reached peak potential (${player.potential}).")
        }
        val baseCost = 220 + (player.overallRating - 55).coerceAtLeast(0) * 28
        val discount = (1f - save.stadium.trainingDiscountPercent / 100f).coerceIn(0.6f, 1f)
        val cost = (baseCost * discount).roundToInt()

        if (save.economy.coins < cost) {
            return CareerTransactionResult.Failure("Need $cost Coins to train ${player.name}.")
        }

        val upgradedAttrs = when (player.position.roleGroup) {
            RoleGroup.GOALKEEPER -> player.attributes.copy(
                goalkeeping = player.attributes.goalkeeping + 2,
                passing = player.attributes.passing + 1,
                strength = player.attributes.strength + 1
            )
            RoleGroup.DEFENDER -> player.attributes.copy(
                tackling = player.attributes.tackling + 2,
                strength = player.attributes.strength + 2,
                speed = player.attributes.speed + 1
            )
            RoleGroup.MIDFIELDER -> player.attributes.copy(
                passing = player.attributes.passing + 2,
                ballControl = player.attributes.ballControl + 2,
                stamina = player.attributes.stamina + 1
            )
            RoleGroup.FORWARD -> player.attributes.copy(
                shooting = player.attributes.shooting + 2,
                dribbling = player.attributes.dribbling + 2,
                speed = player.attributes.speed + 1
            )
        }.clamped()

        val updatedPlayer = player.copy(attributes = upgradedAttrs).validated()
        val updatedSquad = save.playerClub.squad.map { if (it.id == playerId) updatedPlayer else it }
        return CareerTransactionResult.Success(
            updatedSave = save.copy(
                playerClub = save.playerClub.copy(squad = updatedSquad),
                economy = save.economy.copy(coins = save.economy.coins - cost)
            ),
            message = "${player.name} trained! OVR ${player.overallRating} -> ${updatedPlayer.overallRating}"
        )
    }

    fun recoverSquadFitness(save: CareerSave, fullTeamBoost: Boolean): CareerTransactionResult {
        val cost = if (fullTeamBoost) 180 else 0
        if (save.economy.coins < cost) {
            return CareerTransactionResult.Failure("Need $cost Coins for team recovery session.")
        }
        val gain = if (fullTeamBoost) 100f else 18f
        val updatedSquad = save.playerClub.squad.map { p ->
            p.copy(currentFitness = if (fullTeamBoost) 100f else (p.currentFitness + gain).coerceAtMost(100f))
        }
        return CareerTransactionResult.Success(
            updatedSave = save.copy(
                playerClub = save.playerClub.copy(squad = updatedSquad),
                economy = save.economy.copy(coins = save.economy.coins - cost)
            ),
            message = "Squad fitness restored!"
        )
    }

    fun buyPlayer(save: CareerSave, listing: TransferListing): CareerTransactionResult {
        if (save.economy.coins < listing.priceCoins) {
            return CareerTransactionResult.Failure("Insufficient Coins (need ${listing.priceCoins}).")
        }
        if (save.playerClub.squad.any { it.id == listing.player.id || it.name == listing.player.name }) {
            return CareerTransactionResult.Failure("${listing.player.name} is already in your club.")
        }
        if (save.playerClub.squad.size >= 24) {
            return CareerTransactionResult.Failure("Squad full (max 24 players). Sell a player first.")
        }

        val usedNumbers = save.playerClub.squad.map { it.shirtNumber }.toSet()
        val nextNum = (1..99).firstOrNull { it !in usedNumbers } ?: 99
        val signedPlayer = listing.player.copy(shirtNumber = nextNum, currentFitness = 100f)

        val updatedSquad = save.playerClub.squad + signedPlayer
        val updatedBench = save.playerClub.benchIds + signedPlayer.id
        val remainingListings = save.transferMarket.listings.filterNot { it.player.id == listing.player.id }

        return CareerTransactionResult.Success(
            updatedSave = save.copy(
                playerClub = save.playerClub.copy(squad = updatedSquad, benchIds = updatedBench),
                economy = save.economy.copy(coins = save.economy.coins - listing.priceCoins),
                transferMarket = save.transferMarket.copy(listings = remainingListings)
            ),
            message = "Signed ${signedPlayer.name} (${signedPlayer.overallRating} OVR)!"
        )
    }

    fun sellPlayer(save: CareerSave, playerId: String): CareerTransactionResult {
        val club = save.playerClub
        if (club.squad.size <= 12) {
            return CareerTransactionResult.Failure("Cannot sell: minimum squad size is 12 players.")
        }
        val player = club.squad.firstOrNull { it.id == playerId }
            ?: return CareerTransactionResult.Failure("Player not found.")
        if (player.position == PlayerPosition.GK && club.squad.count { it.position == PlayerPosition.GK } <= 1) {
            return CareerTransactionResult.Failure("Cannot sell your only Goalkeeper.")
        }
        if (player.id in club.startingIds) {
            return CareerTransactionResult.Failure("Move ${player.name} to the bench before selling.")
        }

        val sellValue = (player.marketValueCoins * 0.78f).roundToInt()
        return CareerTransactionResult.Success(
            updatedSave = save.copy(
                playerClub = club.copy(
                    squad = club.squad.filterNot { it.id == playerId },
                    benchIds = club.benchIds.filterNot { it == playerId }
                ),
                economy = save.economy.copy(
                    coins = save.economy.coins + sellValue,
                    totalCoinsEarned = save.economy.totalCoinsEarned + sellValue
                )
            ),
            message = "Sold ${player.name} for $sellValue Coins."
        )
    }

    fun upgradeStadiumSection(save: CareerSave, section: StadiumSection): CareerTransactionResult {
        val currentLevel = save.stadium.levelOf(section)
        if (currentLevel >= section.maxLevel) {
            return CareerTransactionResult.Failure("${section.displayName} is already at Max Level.")
        }
        val cost = save.stadium.upgradeCost(section)
        if (save.economy.coins < cost) {
            return CareerTransactionResult.Failure("Need $cost Coins to upgrade ${section.displayName}.")
        }
        val upgraded = save.stadium.upgraded(section)
        return CareerTransactionResult.Success(
            updatedSave = save.copy(
                stadium = upgraded,
                economy = save.economy.copy(coins = save.economy.coins - cost)
            ),
            message = "${section.displayName} upgraded to Level ${upgraded.levelOf(section)}!"
        )
    }

    /**
     * Finalizes a match, prevents duplicate reward claiming via matchTransactionId,
     * updates league standings or cup bracket, handles season end / promotion / relegation,
     * refreshes the transfer market, and recovers bench fitness.
     */
    fun processMatchCompletion(
        save: CareerSave,
        matchTransactionId: String,
        isCupMatch: Boolean,
        playerGoals: Int,
        opponentGoals: Int,
        difficulty: AIDifficulty,
        playerWonPenalties: Boolean = false
    ): Pair<CareerSave, MatchRewardResult> {
        // Duplicate reward protection
        if (matchTransactionId in save.economy.processedRewardIds) {
            return save to MatchRewardResult(
                rewardTransactionId = matchTransactionId,
                baseCompletionCoins = 0,
                winBonusCoins = 0,
                goalBonusCoins = 0,
                cleanSheetBonusCoins = 0,
                stadiumIncomeCoins = 0,
                difficultyMultiplier = difficulty.rewardMultiplier,
                totalCoinsAwarded = 0
            )
        }

        val won = playerGoals > opponentGoals || (playerGoals == opponentGoals && playerWonPenalties)
        val drawn = playerGoals == opponentGoals && !isCupMatch
        val baseCompletion = 180
        val winBonus = when {
            won -> 260
            drawn -> 110
            else -> 0
        }
        val goalBonus = playerGoals * 45
        val cleanSheetBonus = if (opponentGoals == 0) 120 else 0
        val stadiumIncome = save.stadium.matchIncomeBonusCoins
        val subtotal = baseCompletion + winBonus + goalBonus + cleanSheetBonus + stadiumIncome
        val totalCoins = (subtotal * difficulty.rewardMultiplier).roundToInt()

        var updatedSave = save.copy(
            economy = save.economy.copy(
                coins = save.economy.coins + totalCoins,
                totalCoinsEarned = save.economy.totalCoinsEarned + totalCoins,
                processedRewardIds = save.economy.processedRewardIds + matchTransactionId
            ),
            matchesPlayed = save.matchesPlayed + 1
        )

        // Apply fatigue to starters & recovery to bench
        val starterSet = updatedSave.playerClub.startingIds.toSet()
        updatedSave = updatedSave.copy(
            playerClub = updatedSave.playerClub.copy(
                squad = updatedSave.playerClub.squad.map { p ->
                    val nextFit = if (p.id in starterSet) {
                        (p.currentFitness - 14f).coerceAtLeast(45f)
                    } else {
                        (p.currentFitness + 22f).coerceAtMost(100f)
                    }
                    p.copy(currentFitness = nextFit)
                }
            )
        )

        // Refresh transfer market after every match
        val nextSeed = save.transferMarket.refreshSeed + 7919L
        updatedSave = updatedSave.copy(
            transferMarket = TransferMarketData(
                refreshSeed = nextSeed,
                listings = SquadGenerator.generateTransferListings(updatedSave.league.division, nextSeed)
            )
        )

        var promotedTo: Division? = null
        var relegatedTo: Division? = null
        var trophyWon: TrophyRecord? = null

        if (isCupMatch) {
            val (cupSave, cupTrophy) = advanceCupAfterUserMatch(
                updatedSave,
                playerGoals,
                opponentGoals,
                won
            )
            updatedSave = cupSave
            trophyWon = cupTrophy
        } else {
            val (leagueSave, promo, releg, leagueTrophy) = advanceLeagueMatchday(
                updatedSave,
                playerGoals,
                opponentGoals
            )
            updatedSave = leagueSave
            promotedTo = promo
            relegatedTo = releg
            trophyWon = leagueTrophy
        }

        val rewardResult = MatchRewardResult(
            rewardTransactionId = matchTransactionId,
            baseCompletionCoins = baseCompletion,
            winBonusCoins = winBonus,
            goalBonusCoins = goalBonus,
            cleanSheetBonusCoins = cleanSheetBonus,
            stadiumIncomeCoins = stadiumIncome,
            difficultyMultiplier = difficulty.rewardMultiplier,
            totalCoinsAwarded = totalCoins,
            promotedTo = promotedTo,
            relegatedTo = relegatedTo,
            trophyWon = trophyWon
        )
        return updatedSave to rewardResult
    }

    private data class LeagueAdvanceResult(
        val save: CareerSave,
        val promoted: Division?,
        val relegated: Division?,
        val trophy: TrophyRecord?
    )

    private fun advanceLeagueMatchday(
        save: CareerSave,
        playerGoals: Int,
        opponentGoals: Int
    ): LeagueAdvanceResult {
        val league = save.league
        val md = league.currentMatchday
        val rng = Random(save.transferMarket.refreshSeed + md * 17L)
        val teamOvrMap = (listOf(save.playerClub) + league.opponents).associate { it.id to it.teamOvr }

        val updatedStandingsMap = league.standings.associateBy { it.teamId }.toMutableMap()
        val updatedFixtures = league.fixtures.map { fx ->
            if (fx.matchday != md || fx.isPlayed) {
                fx
            } else {
                val (hg, ag) = when {
                    fx.homeTeamId == save.playerClub.id -> playerGoals to opponentGoals
                    fx.awayTeamId == save.playerClub.id -> opponentGoals to playerGoals
                    else -> {
                        val hOvr = teamOvrMap[fx.homeTeamId] ?: 65
                        val aOvr = teamOvrMap[fx.awayTeamId] ?: 65
                        val diff = (hOvr - aOvr) * 0.04f
                        val gH = (rng.nextInt(0, 4) + if (diff > 0.25f) 1 else 0).coerceAtMost(5)
                        val gA = (rng.nextInt(0, 3) + if (diff < -0.25f) 1 else 0).coerceAtMost(5)
                        gH to gA
                    }
                }
                applyResultToStanding(updatedStandingsMap, fx.homeTeamId, hg, ag)
                applyResultToStanding(updatedStandingsMap, fx.awayTeamId, ag, hg)
                fx.copy(homeGoals = hg, awayGoals = ag, isPlayed = true)
            }
        }

        val sortedStandings = updatedStandingsMap.values.sortedWith(
            compareByDescending<LeagueStanding> { it.points }
                .thenByDescending { it.goalDifference }
                .thenByDescending { it.goalsFor }
        )

        val totalMatchdays = updatedFixtures.maxOfOrNull { it.matchday } ?: 7
        if (md < totalMatchdays) {
            val nextLeague = league.copy(
                currentMatchday = md + 1,
                standings = sortedStandings,
                fixtures = updatedFixtures
            )
            return LeagueAdvanceResult(save.copy(league = nextLeague), null, null, null)
        }

        // End of season! Evaluate promotion, relegation, title trophy, player aging
        val playerRank = sortedStandings.indexOfFirst { it.teamId == save.playerClub.id } + 1
        val curDiv = league.division
        val nextDivIndex = Division.entries.indexOf(curDiv)
        var newDiv = curDiv
        var promoted: Division? = null
        var relegated: Division? = null
        var trophy: TrophyRecord? = null
        var extraCoins = 0

        if (playerRank == 1) {
            trophy = TrophyRecord(
                title = "${curDiv.displayName} Champions",
                season = league.seasonNumber,
                division = curDiv.displayName
            )
            extraCoins += curDiv.promotionCoins
        }

        if (playerRank <= 2 && nextDivIndex < Division.entries.lastIndex &&
            save.stadium.seatingCapacity >= curDiv.requiredStadiumCapacity
        ) {
            newDiv = Division.entries[nextDivIndex + 1]
            promoted = newDiv
            extraCoins += curDiv.promotionCoins / 2
        } else if (playerRank >= 7 && nextDivIndex > 0) {
            newDiv = Division.entries[nextDivIndex - 1]
            relegated = newDiv
        }

        // Age players by 1 season & retire players > 37
        val agedSquad = save.playerClub.squad.map { p ->
            val nextAge = p.age + 1
            if (nextAge >= 38) {
                SquadGenerator.generatePlayer(p.position, 64, p.shirtNumber, rng).copy(age = 18)
            } else {
                p.copy(age = nextAge, currentFitness = 100f)
            }
        }
        val nextClub = save.playerClub.copy(squad = agedSquad)
        val nextLeague = buildLeagueForSeason(nextClub, newDiv, league.seasonNumber + 1, save.transferMarket.refreshSeed)
        val nextCup = buildKnockoutCup(nextClub, nextLeague.opponents)

        val finalSave = save.copy(
            playerClub = nextClub,
            league = nextLeague,
            tournament = nextCup,
            trophies = if (trophy != null) save.trophies + trophy else save.trophies,
            economy = save.economy.copy(
                coins = save.economy.coins + extraCoins,
                totalCoinsEarned = save.economy.totalCoinsEarned + extraCoins
            )
        )
        return LeagueAdvanceResult(finalSave, promoted, relegated, trophy)
    }

    private fun advanceCupAfterUserMatch(
        save: CareerSave,
        playerGoals: Int,
        opponentGoals: Int,
        playerWon: Boolean
    ): Pair<CareerSave, TrophyRecord?> {
        val cup = save.tournament
        val stage = cup.currentStage
        val rng = Random(save.transferMarket.refreshSeed + stage.ordinal * 29L)

        val resolvedStageMatches = cup.matches.map { m ->
            if (m.stage != stage || m.winnerTeamId != null) {
                m
            } else if (m.homeTeamId == save.playerClub.id || m.awayTeamId == save.playerClub.id) {
                val isHome = m.homeTeamId == save.playerClub.id
                val hg = if (isHome) playerGoals else opponentGoals
                val ag = if (isHome) opponentGoals else playerGoals
                val winnerId = if (playerWon) save.playerClub.id else (if (isHome) m.awayTeamId else m.homeTeamId)
                m.copy(homeGoals = hg, awayGoals = ag, winnerTeamId = winnerId)
            } else {
                val hg = rng.nextInt(0, 4)
                var ag = rng.nextInt(0, 4)
                if (hg == ag) ag += 1
                m.copy(homeGoals = hg, awayGoals = ag, winnerTeamId = if (hg > ag) m.homeTeamId else m.awayTeamId)
            }
        }

        if (!playerWon) {
            return save.copy(
                tournament = cup.copy(matches = resolvedStageMatches, isEliminated = true, isCompleted = true)
            ) to null
        }

        val stageWinners = resolvedStageMatches.filter { it.stage == stage }.mapNotNull { m ->
            val wId = m.winnerTeamId ?: return@mapNotNull null
            val wName = if (wId == m.homeTeamId) m.homeTeamName else m.awayTeamName
            wId to wName
        }

        return when (stage) {
            CupStage.QUARTER_FINAL -> {
                val sf = listOf(
                    CupMatch(stage = CupStage.SEMI_FINAL, homeTeamId = stageWinners[0].first, homeTeamName = stageWinners[0].second, awayTeamId = stageWinners[1].first, awayTeamName = stageWinners[1].second),
                    CupMatch(stage = CupStage.SEMI_FINAL, homeTeamId = stageWinners[2].first, homeTeamName = stageWinners[2].second, awayTeamId = stageWinners[3].first, awayTeamName = stageWinners[3].second)
                )
                save.copy(tournament = cup.copy(currentStage = CupStage.SEMI_FINAL, matches = resolvedStageMatches + sf)) to null
            }

            CupStage.SEMI_FINAL -> {
                val finalMatch = CupMatch(
                    stage = CupStage.FINAL,
                    homeTeamId = stageWinners[0].first,
                    homeTeamName = stageWinners[0].second,
                    awayTeamId = stageWinners[1].first,
                    awayTeamName = stageWinners[1].second
                )
                save.copy(tournament = cup.copy(currentStage = CupStage.FINAL, matches = resolvedStageMatches + finalMatch)) to null
            }

            CupStage.FINAL, CupStage.CHAMPION -> {
                val cupTrophy = TrophyRecord(
                    title = cup.cupName,
                    season = save.league.seasonNumber,
                    division = save.league.division.displayName
                )
                val cupBonus = 1500
                save.copy(
                    tournament = cup.copy(currentStage = CupStage.CHAMPION, matches = resolvedStageMatches, isCompleted = true),
                    trophies = save.trophies + cupTrophy,
                    economy = save.economy.copy(
                        coins = save.economy.coins + cupBonus,
                        totalCoinsEarned = save.economy.totalCoinsEarned + cupBonus
                    )
                ) to cupTrophy
            }
        }
    }

    private fun applyResultToStanding(
        map: MutableMap<String, LeagueStanding>,
        teamId: String,
        gf: Int,
        ga: Int
    ) {
        val prev = map[teamId] ?: return
        map[teamId] = prev.copy(
            played = prev.played + 1,
            won = prev.won + if (gf > ga) 1 else 0,
            drawn = prev.drawn + if (gf == ga) 1 else 0,
            lost = prev.lost + if (gf < ga) 1 else 0,
            goalsFor = prev.goalsFor + gf,
            goalsAgainst = prev.goalsAgainst + ga
        )
    }
}
