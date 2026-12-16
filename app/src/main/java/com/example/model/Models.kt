package com.example.model

import com.example.core.AIDifficulty
import com.example.core.GraphicsPreset
import com.example.core.Vec3
import java.util.UUID
import kotlin.math.roundToInt

enum class PlayerPosition(val code: String, val roleGroup: RoleGroup) {
    GK("GK", RoleGroup.GOALKEEPER),
    LB("LB", RoleGroup.DEFENDER),
    CB("CB", RoleGroup.DEFENDER),
    RB("RB", RoleGroup.DEFENDER),
    CDM("CDM", RoleGroup.MIDFIELDER),
    CM("CM", RoleGroup.MIDFIELDER),
    CAM("CAM", RoleGroup.MIDFIELDER),
    LW("LW", RoleGroup.FORWARD),
    RW("RW", RoleGroup.FORWARD),
    ST("ST", RoleGroup.FORWARD)
}

enum class RoleGroup { GOALKEEPER, DEFENDER, MIDFIELDER, FORWARD }

enum class PreferredFoot { RIGHT, LEFT }

enum class Formation(
    val displayName: String,
    val slots: List<PlayerPosition>
) {
    F_4_3_3(
        "4-3-3",
        listOf(
            PlayerPosition.GK,
            PlayerPosition.LB, PlayerPosition.CB, PlayerPosition.CB, PlayerPosition.RB,
            PlayerPosition.CDM, PlayerPosition.CM, PlayerPosition.CAM,
            PlayerPosition.LW, PlayerPosition.ST, PlayerPosition.RW
        )
    ),
    F_4_4_2(
        "4-4-2",
        listOf(
            PlayerPosition.GK,
            PlayerPosition.LB, PlayerPosition.CB, PlayerPosition.CB, PlayerPosition.RB,
            PlayerPosition.LW, PlayerPosition.CM, PlayerPosition.CM, PlayerPosition.RW,
            PlayerPosition.ST, PlayerPosition.ST
        )
    ),
    F_3_5_2(
        "3-5-2",
        listOf(
            PlayerPosition.GK,
            PlayerPosition.CB, PlayerPosition.CB, PlayerPosition.CB,
            PlayerPosition.LB, PlayerPosition.CDM, PlayerPosition.CM, PlayerPosition.CAM, PlayerPosition.RB,
            PlayerPosition.ST, PlayerPosition.ST
        )
    ),
    F_4_2_3_1(
        "4-2-3-1",
        listOf(
            PlayerPosition.GK,
            PlayerPosition.LB, PlayerPosition.CB, PlayerPosition.CB, PlayerPosition.RB,
            PlayerPosition.CDM, PlayerPosition.CDM,
            PlayerPosition.LW, PlayerPosition.CAM, PlayerPosition.RW,
            PlayerPosition.ST
        )
    ),
    F_4_1_4_1(
        "4-1-4-1",
        listOf(
            PlayerPosition.GK,
            PlayerPosition.LB, PlayerPosition.CB, PlayerPosition.CB, PlayerPosition.RB,
            PlayerPosition.CDM,
            PlayerPosition.LW, PlayerPosition.CM, PlayerPosition.CM, PlayerPosition.RW,
            PlayerPosition.ST
        )
    )
}

enum class KitPattern(val displayName: String) {
    SOLID("Solid Classic"),
    VERTICAL_STRIPES("Vertical Stripes"),
    HORIZONTAL_HOOPS("Hoops"),
    DIAGONAL_SASH("Diagonal Sash"),
    HALF_AND_HALF("Half & Half")
}

enum class BadgeShape(val displayName: String) {
    SHIELD("Classic Shield"),
    CREST("Royal Crest"),
    DIAMOND("Diamond"),
    CIRCLE("Heritage Circle")
}

enum class BadgeIcon(val displayName: String) {
    CROWN("Crown"),
    STAR("Champion Star"),
    BOLT("Lightning"),
    EAGLE("Wings"),
    BALL("Classic Ball")
}

data class KitDesign(
    val primaryColorHex: Long = 0xFF10B981,
    val secondaryColorHex: Long = 0xFFFFFFFF,
    val accentColorHex: Long = 0xFFF59E0B,
    val pattern: KitPattern = KitPattern.VERTICAL_STRIPES
)

data class ClubIdentity(
    val clubName: String = "Aveon United",
    val shortCode: String = "AVE",
    val badgeShape: BadgeShape = BadgeShape.SHIELD,
    val badgeIcon: BadgeIcon = BadgeIcon.CROWN,
    val badgePrimaryHex: Long = 0xFF10B981,
    val badgeSecondaryHex: Long = 0xFFF59E0B,
    val homeKit: KitDesign = KitDesign(),
    val awayKit: KitDesign = KitDesign(
        primaryColorHex = 0xFF0F172A,
        secondaryColorHex = 0xFFF59E0B,
        accentColorHex = 0xFF38BDF8,
        pattern = KitPattern.DIAGONAL_SASH
    )
) {
    fun validated(): ClubIdentity {
        val cleanName = clubName.trim().ifEmpty { "Aveon United" }.take(24)
        val cleanCode = shortCode.trim().uppercase()
            .filter { it.isLetterOrDigit() }
            .ifEmpty { cleanName.take(3).uppercase() }
            .take(3)
        return copy(clubName = cleanName, shortCode = cleanCode)
    }
}

data class PlayerAttributes(
    val speed: Int = 70,
    val acceleration: Int = 70,
    val stamina: Int = 72,
    val shooting: Int = 68,
    val passing: Int = 70,
    val tackling: Int = 66,
    val ballControl: Int = 70,
    val dribbling: Int = 70,
    val strength: Int = 68,
    val goalkeeping: Int = 30
) {
    fun clamped(): PlayerAttributes = PlayerAttributes(
        speed = speed.coerceIn(40, 99),
        acceleration = acceleration.coerceIn(40, 99),
        stamina = stamina.coerceIn(40, 99),
        shooting = shooting.coerceIn(40, 99),
        passing = passing.coerceIn(40, 99),
        tackling = tackling.coerceIn(40, 99),
        ballControl = ballControl.coerceIn(40, 99),
        dribbling = dribbling.coerceIn(40, 99),
        strength = strength.coerceIn(40, 99),
        goalkeeping = goalkeeping.coerceIn(20, 99)
    )
}

data class PlayerData(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val age: Int = 22,
    val nationality: String = "ENG",
    val position: PlayerPosition = PlayerPosition.CM,
    val preferredFoot: PreferredFoot = PreferredFoot.RIGHT,
    val attributes: PlayerAttributes = PlayerAttributes(),
    val potential: Int = 82,
    val shirtNumber: Int = 10,
    val currentFitness: Float = 100f,
    val seasonGoals: Int = 0,
    val seasonAssists: Int = 0,
    val yellowCards: Int = 0,
    val redCards: Int = 0,
    val isRetired: Boolean = false
) {
    val overallRating: Int
        get() = calculatePositionWeightedOvr(position, attributes)

    val marketValueCoins: Int
        get() {
            val ovr = overallRating
            val ageFactor = when {
                age <= 22 -> 1.25f
                age <= 27 -> 1.15f
                age <= 31 -> 0.95f
                else -> 0.7f
            }
            val base = ((ovr - 45).coerceAtLeast(5)) * ((ovr - 45).coerceAtLeast(5)) * 18
            return (base * ageFactor).roundToInt().coerceAtLeast(350)
        }

    val weeklySalaryCoins: Int
        get() = (marketValueCoins / 45).coerceAtLeast(40)

    fun validated(): PlayerData = copy(
        name = name.ifBlank { "Academy Player" },
        age = age.coerceIn(17, 42),
        attributes = attributes.clamped(),
        potential = potential.coerceIn(overallRating, 96),
        currentFitness = currentFitness.coerceIn(15f, 100f),
        shirtNumber = shirtNumber.coerceIn(1, 99)
    )

    companion object {
        fun calculatePositionWeightedOvr(pos: PlayerPosition, a: PlayerAttributes): Int {
            val score = when (pos.roleGroup) {
                RoleGroup.GOALKEEPER ->
                    a.goalkeeping * 0.62f + a.passing * 0.10f + a.strength * 0.14f +
                        a.acceleration * 0.08f + a.stamina * 0.06f

                RoleGroup.DEFENDER ->
                    a.tackling * 0.30f + a.strength * 0.18f + a.speed * 0.14f +
                        a.acceleration * 0.10f + a.passing * 0.12f + a.stamina * 0.10f +
                        a.ballControl * 0.06f

                RoleGroup.MIDFIELDER ->
                    a.passing * 0.25f + a.ballControl * 0.18f + a.dribbling * 0.14f +
                        a.stamina * 0.14f + a.tackling * 0.10f + a.shooting * 0.10f +
                        a.speed * 0.09f

                RoleGroup.FORWARD ->
                    a.shooting * 0.28f + a.dribbling * 0.18f + a.speed * 0.16f +
                        a.acceleration * 0.14f + a.ballControl * 0.14f + a.passing * 0.06f +
                        a.strength * 0.04f
            }
            return score.roundToInt().coerceIn(50, 97)
        }
    }
}

data class TeamData(
    val id: String = UUID.randomUUID().toString(),
    val identity: ClubIdentity = ClubIdentity(),
    val formation: Formation = Formation.F_4_3_3,
    val squad: List<PlayerData> = emptyList(),
    val startingIds: List<String> = emptyList(),
    val benchIds: List<String> = emptyList()
) {
    val teamOvr: Int
        get() {
            val starters = startingPlayers()
            if (starters.isEmpty()) return 65
            return starters.map { it.overallRating }.average().roundToInt()
        }

    fun startingPlayers(): List<PlayerData> {
        val map = squad.associateBy { it.id }
        val resolved = startingIds.mapNotNull { map[it] }
        return if (resolved.size == 11) resolved else squad.take(11)
    }

    fun benchPlayers(): List<PlayerData> {
        val startSet = startingPlayers().map { it.id }.toSet()
        return squad.filter { it.id !in startSet }
    }
}

enum class StadiumSection(val displayName: String, val baseCost: Int, val maxLevel: Int) {
    NORTH_STAND("North Stand", 800, 5),
    SOUTH_STAND("South Stand", 800, 5),
    EAST_STAND("East Stand", 950, 5),
    WEST_STAND("West Stand", 950, 5),
    ROOF("Stadium Roof", 1400, 3),
    FLOODLIGHTS("Floodlights", 700, 4),
    PITCH_QUALITY("Pitch Turf", 650, 4),
    TRAINING_FACILITY("Training Complex", 1100, 4)
}

data class StadiumData(
    val stadiumName: String = "Aveon Arena",
    val northStandLevel: Int = 1,
    val southStandLevel: Int = 1,
    val eastStandLevel: Int = 1,
    val westStandLevel: Int = 1,
    val roofLevel: Int = 0,
    val floodlightLevel: Int = 1,
    val pitchQualityLevel: Int = 1,
    val trainingFacilityLevel: Int = 1
) {
    val overallLevel: Int
        get() = ((northStandLevel + southStandLevel + eastStandLevel + westStandLevel +
            roofLevel + floodlightLevel + pitchQualityLevel + trainingFacilityLevel) / 8f).roundToInt()

    val seatingCapacity: Int
        get() = 4000 +
            northStandLevel * 3200 +
            southStandLevel * 3200 +
            eastStandLevel * 3800 +
            westStandLevel * 3800 +
            roofLevel * 2000

    val matchIncomeBonusCoins: Int
        get() = (seatingCapacity / 45) + floodlightLevel * 35 + pitchQualityLevel * 25

    val trainingDiscountPercent: Int
        get() = (trainingFacilityLevel - 1) * 8

    fun levelOf(section: StadiumSection): Int = when (section) {
        StadiumSection.NORTH_STAND -> northStandLevel
        StadiumSection.SOUTH_STAND -> southStandLevel
        StadiumSection.EAST_STAND -> eastStandLevel
        StadiumSection.WEST_STAND -> westStandLevel
        StadiumSection.ROOF -> roofLevel
        StadiumSection.FLOODLIGHTS -> floodlightLevel
        StadiumSection.PITCH_QUALITY -> pitchQualityLevel
        StadiumSection.TRAINING_FACILITY -> trainingFacilityLevel
    }

    fun upgradeCost(section: StadiumSection): Int {
        val current = levelOf(section)
        return (section.baseCost * (1f + current * 0.65f)).roundToInt()
    }

    fun upgraded(section: StadiumSection): StadiumData = when (section) {
        StadiumSection.NORTH_STAND -> copy(northStandLevel = (northStandLevel + 1).coerceAtMost(section.maxLevel))
        StadiumSection.SOUTH_STAND -> copy(southStandLevel = (southStandLevel + 1).coerceAtMost(section.maxLevel))
        StadiumSection.EAST_STAND -> copy(eastStandLevel = (eastStandLevel + 1).coerceAtMost(section.maxLevel))
        StadiumSection.WEST_STAND -> copy(westStandLevel = (westStandLevel + 1).coerceAtMost(section.maxLevel))
        StadiumSection.ROOF -> copy(roofLevel = (roofLevel + 1).coerceAtMost(section.maxLevel))
        StadiumSection.FLOODLIGHTS -> copy(floodlightLevel = (floodlightLevel + 1).coerceAtMost(section.maxLevel))
        StadiumSection.PITCH_QUALITY -> copy(pitchQualityLevel = (pitchQualityLevel + 1).coerceAtMost(section.maxLevel))
        StadiumSection.TRAINING_FACILITY -> copy(trainingFacilityLevel = (trainingFacilityLevel + 1).coerceAtMost(section.maxLevel))
    }
}

enum class Division(
    val level: Int,
    val displayName: String,
    val teamOvrMin: Int,
    val teamOvrMax: Int,
    val requiredStadiumCapacity: Int,
    val promotionCoins: Int
) {
    ACADEMY(1, "Academy Division", 58, 66, 12000, 1800),
    AMATEUR(2, "Amateur Division", 66, 74, 20000, 3200),
    PRO(3, "Pro Division", 74, 83, 30000, 5500),
    ELITE_CHAMPIONS(4, "Elite Champions League", 83, 92, 40000, 10000)
}

data class LeagueStanding(
    val teamId: String,
    val teamName: String,
    val shortCode: String,
    val ovr: Int,
    val played: Int = 0,
    val won: Int = 0,
    val drawn: Int = 0,
    val lost: Int = 0,
    val goalsFor: Int = 0,
    val goalsAgainst: Int = 0
) {
    val goalDifference: Int get() = goalsFor - goalsAgainst
    val points: Int get() = won * 3 + drawn
}

data class Fixture(
    val id: String = UUID.randomUUID().toString(),
    val matchday: Int,
    val homeTeamId: String,
    val homeTeamName: String,
    val awayTeamId: String,
    val awayTeamName: String,
    val homeGoals: Int? = null,
    val awayGoals: Int? = null,
    val isPlayed: Boolean = false
)

data class LeagueData(
    val seasonNumber: Int = 1,
    val division: Division = Division.ACADEMY,
    val currentMatchday: Int = 1,
    val standings: List<LeagueStanding> = emptyList(),
    val fixtures: List<Fixture> = emptyList(),
    val opponents: List<TeamData> = emptyList()
)

enum class CupStage(val displayName: String) {
    QUARTER_FINAL("Quarter-Final"),
    SEMI_FINAL("Semi-Final"),
    FINAL("Cup Final"),
    CHAMPION("Cup Winner")
}

data class CupMatch(
    val id: String = UUID.randomUUID().toString(),
    val stage: CupStage,
    val homeTeamId: String,
    val homeTeamName: String,
    val awayTeamId: String,
    val awayTeamName: String,
    val homeGoals: Int? = null,
    val awayGoals: Int? = null,
    val winnerTeamId: String? = null
)

data class TournamentData(
    val cupName: String = "Aveon Challenge Cup",
    val currentStage: CupStage = CupStage.QUARTER_FINAL,
    val matches: List<CupMatch> = emptyList(),
    val isEliminated: Boolean = false,
    val isCompleted: Boolean = false
)

data class TransferListing(
    val player: PlayerData,
    val priceCoins: Int,
    val sellerClub: String
)

data class TransferMarketData(
    val refreshSeed: Long = 101L,
    val listings: List<TransferListing> = emptyList()
)

data class EconomyData(
    val coins: Int = 2500,
    val gems: Int = 15,
    val totalCoinsEarned: Int = 2500,
    val processedRewardIds: Set<String> = emptySet()
)

data class GameSettings(
    val difficulty: AIDifficulty = AIDifficulty.AMATEUR,
    val graphicsPreset: GraphicsPreset = GraphicsPreset.MEDIUM,
    val joystickSensitivity: Float = 1.0f,
    val buttonScale: Float = 1.0f,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val showOffsideLine: Boolean = true,
    val matchHalfMinutes: Int = 2
)

data class TrophyRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val season: Int,
    val division: String
)

data class CareerSave(
    val schemaVersion: Int = 2,
    val careerId: String = UUID.randomUUID().toString(),
    val lastSavedTimestamp: Long = System.currentTimeMillis(),
    val playerClub: TeamData = TeamData(),
    val stadium: StadiumData = StadiumData(),
    val economy: EconomyData = EconomyData(),
    val league: LeagueData = LeagueData(),
    val tournament: TournamentData = TournamentData(),
    val transferMarket: TransferMarketData = TransferMarketData(),
    val trophies: List<TrophyRecord> = emptyList(),
    val matchesPlayed: Int = 0
)

enum class MatchPhase {
    PRE_KICKOFF,
    FIRST_HALF,
    HALF_TIME,
    SECOND_HALF,
    EXTRA_TIME_1,
    EXTRA_TIME_2,
    PENALTY_SHOOTOUT,
    FULL_TIME
}

enum class RestartType {
    NONE,
    KICK_OFF,
    THROW_IN,
    GOAL_KICK,
    CORNER_KICK,
    DIRECT_FREE_KICK,
    INDIRECT_FREE_KICK,
    PENALTY_KICK
}

enum class MatchEventType {
    GOAL,
    YELLOW_CARD,
    RED_CARD,
    OFFSIDE,
    FOUL,
    SUBSTITUTION,
    SAVE,
    WOODWORK
}

data class MatchEvent(
    val minute: Int,
    val type: MatchEventType,
    val isHomeTeam: Boolean,
    val playerName: String,
    val detail: String = ""
)

data class MatchStats(
    val homePossessionTicks: Int = 1,
    val awayPossessionTicks: Int = 1,
    val homeShots: Int = 0,
    val awayShots: Int = 0,
    val homeShotsOnTarget: Int = 0,
    val awayShotsOnTarget: Int = 0,
    val homePasses: Int = 0,
    val awayPasses: Int = 0,
    val homeTackles: Int = 0,
    val awayTackles: Int = 0,
    val homeCorners: Int = 0,
    val awayCorners: Int = 0,
    val homeOffsides: Int = 0,
    val awayOffsides: Int = 0
) {
    val homePossessionPercent: Int
        get() {
            val total = (homePossessionTicks + awayPossessionTicks).coerceAtLeast(1)
            return ((homePossessionTicks.toFloat() / total) * 100f).roundToInt().coerceIn(5, 95)
        }
}

data class OffsideReplayLine(
    val lineX: Float,
    val attackerX: Float,
    val active: Boolean = false
)

data class MatchState(
    val matchId: String = UUID.randomUUID().toString(),
    val isCareerFixture: Boolean = false,
    val isCupMatch: Boolean = false,
    val allowExtraTimeAndPenalties: Boolean = false,
    val phase: MatchPhase = MatchPhase.PRE_KICKOFF,
    val restartType: RestartType = RestartType.KICK_OFF,
    val restartIsHome: Boolean = true,
    val restartPosition: Vec3 = Vec3.ZERO,
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val penaltyHomeScore: Int = 0,
    val penaltyAwayScore: Int = 0,
    val penaltyRound: Int = 0,
    val matchMinute: Int = 0,
    val halfElapsedSec: Float = 0f,
    val halfDurationSec: Float = 90f,
    val bannerText: String = "KICK-OFF",
    val bannerTimerSec: Float = 2.0f,
    val commentaryText: String = "Welcome to Aveon Arena!",
    val stats: MatchStats = MatchStats(),
    val events: List<MatchEvent> = emptyList(),
    val offsideLine: OffsideReplayLine = OffsideReplayLine(0f, 0f, false)
)

data class MatchRewardResult(
    val rewardTransactionId: String,
    val baseCompletionCoins: Int,
    val winBonusCoins: Int,
    val goalBonusCoins: Int,
    val cleanSheetBonusCoins: Int,
    val stadiumIncomeCoins: Int,
    val difficultyMultiplier: Float,
    val totalCoinsAwarded: Int,
    val promotedTo: Division? = null,
    val relegatedTo: Division? = null,
    val trophyWon: TrophyRecord? = null
)
