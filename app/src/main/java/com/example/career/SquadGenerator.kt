package com.example.career

import com.example.model.BadgeIcon
import com.example.model.BadgeShape
import com.example.model.ClubIdentity
import com.example.model.Division
import com.example.model.Formation
import com.example.model.KitDesign
import com.example.model.KitPattern
import com.example.model.PlayerAttributes
import com.example.model.PlayerData
import com.example.model.PlayerPosition
import com.example.model.PreferredFoot
import com.example.model.RoleGroup
import com.example.model.TeamData
import com.example.model.TransferListing
import java.util.UUID
import kotlin.random.Random

/**
 * Deterministic procedural generator for fictional players, starting 16-man squads,
 * rival division clubs, and transfer market scout listings.
 */
object SquadGenerator {

    private val firstNames = listOf(
        "Lucas", "Mateo", "Liam", "Noah", "Hugo", "Julian", "Rafael", "Kaito",
        "Marcus", "Tariq", "Oliver", "Soren", "Marco", "Diego", "Gabriel", "Leo",
        "Callum", "Elias", "Niko", "Victor", "Adrian", "Samir", "Theo", "Rohan",
        "Dante", "Finn", "Milos", "Enzo", "Kieran", "Yusuf", "Henrik", "Caleb"
    )

    private val lastNames = listOf(
        "Vance", "Moretti", "Silva", "Kowalski", "Lindqvist", "Bauer", "Nakamura", "Diallo",
        "Costa", "Mercer", "Alvarez", "Petrov", "Okafor", "Jensen", "Reyes", "Sterling",
        "Mendes", "Berg", "Sato", "Haddad", "Novak", "Ferreira", "Brooks", "Vega",
        "Keller", "Ramos", "Tavares", "Solis", "Bianchi", "Adebayo", "Ward", "Volkov"
    )

    private val nationalities = listOf(
        "ENG", "ESP", "BRA", "FRA", "GER", "ARG", "JPN", "NED",
        "POR", "ITA", "NOR", "MAR", "USA", "KOR", "CRO", "NGA"
    )

    private val rivalClubTemplates = listOf(
        Triple("Ironworks FC", "IRN", 0xFFDC2626L),
        Triple("Harbor Athletic", "HAR", 0xFF2563EBL),
        Triple("Valleys Sporting", "VAL", 0xFF7C3AEDL),
        Triple("Metro Wanderers", "MET", 0xFF0891B2L),
        Triple("Crown Rangers", "CRN", 0xFFD97706L),
        Triple("Northstar United", "NST", 0xFF059669L),
        Triple("Titan Albion", "TIT", 0xFFDB2777L),
        Triple("Solstice City", "SOL", 0xFF4F46E5L)
    )

    fun generatePlayer(
        position: PlayerPosition,
        targetOvr: Int,
        shirtNumber: Int,
        random: Random
    ): PlayerData {
        val ovr = targetOvr.coerceIn(55, 95)
        val spread = { delta: Int -> (ovr + random.nextInt(-delta, delta + 1)).coerceIn(45, 96) }

        val attrs = when (position.roleGroup) {
            RoleGroup.GOALKEEPER -> PlayerAttributes(
                speed = spread(18) - 10,
                acceleration = spread(16) - 8,
                stamina = spread(12),
                shooting = 38 + random.nextInt(15),
                passing = spread(10) - 4,
                tackling = 42 + random.nextInt(14),
                ballControl = spread(12) - 6,
                dribbling = 40 + random.nextInt(15),
                strength = spread(8),
                goalkeeping = (ovr + random.nextInt(1, 5)).coerceIn(55, 96)
            )

            RoleGroup.DEFENDER -> PlayerAttributes(
                speed = spread(8),
                acceleration = spread(8),
                stamina = spread(7),
                shooting = spread(14) - 10,
                passing = spread(9) - 2,
                tackling = (ovr + random.nextInt(2, 6)).coerceIn(55, 96),
                ballControl = spread(8) - 2,
                dribbling = spread(10) - 5,
                strength = spread(6) + 2,
                goalkeeping = 22 + random.nextInt(10)
            )

            RoleGroup.MIDFIELDER -> PlayerAttributes(
                speed = spread(8),
                acceleration = spread(8),
                stamina = spread(6) + 3,
                shooting = spread(9) - 2,
                passing = (ovr + random.nextInt(2, 6)).coerceIn(55, 96),
                tackling = spread(10) - 3,
                ballControl = spread(6) + 2,
                dribbling = spread(7) + 1,
                strength = spread(10) - 2,
                goalkeeping = 22 + random.nextInt(10)
            )

            RoleGroup.FORWARD -> PlayerAttributes(
                speed = spread(6) + 3,
                acceleration = spread(6) + 3,
                stamina = spread(8),
                shooting = (ovr + random.nextInt(2, 6)).coerceIn(55, 96),
                passing = spread(10) - 3,
                tackling = 42 + random.nextInt(16),
                ballControl = spread(6) + 2,
                dribbling = spread(6) + 2,
                strength = spread(10) - 2,
                goalkeeping = 20 + random.nextInt(10)
            )
        }.clamped()

        val age = random.nextInt(18, 33)
        val potential = (ovr + when {
            age <= 21 -> random.nextInt(6, 14)
            age <= 25 -> random.nextInt(3, 9)
            age <= 29 -> random.nextInt(1, 4)
            else -> 0
        }).coerceIn(ovr, 95)

        val fullName = "${firstNames[random.nextInt(firstNames.size)]} ${lastNames[random.nextInt(lastNames.size)]}"
        return PlayerData(
            id = UUID.nameUUIDFromBytes("$fullName-$shirtNumber-${random.nextLong()}".toByteArray()).toString(),
            name = fullName,
            age = age,
            nationality = nationalities[random.nextInt(nationalities.size)],
            position = position,
            preferredFoot = if (random.nextFloat() < 0.76f) PreferredFoot.RIGHT else PreferredFoot.LEFT,
            attributes = attrs,
            potential = potential,
            shirtNumber = shirtNumber
        ).validated()
    }

    /**
     * Generates a balanced 16-player starter squad (11 starters + 5 subs) rated ~58-67.
     */
    fun generateStartingSquad(seed: Long = System.currentTimeMillis()): List<PlayerData> {
        val rng = Random(seed)
        val positions = listOf(
            // 11 starters matching default 4-3-3
            PlayerPosition.GK,
            PlayerPosition.LB, PlayerPosition.CB, PlayerPosition.CB, PlayerPosition.RB,
            PlayerPosition.CDM, PlayerPosition.CM, PlayerPosition.CAM,
            PlayerPosition.LW, PlayerPosition.ST, PlayerPosition.RW,
            // 5 bench players
            PlayerPosition.GK, PlayerPosition.CB, PlayerPosition.CM, PlayerPosition.RW, PlayerPosition.ST
        )
        return positions.mapIndexed { idx, pos ->
            val baseOvr = if (idx < 11) rng.nextInt(60, 67) else rng.nextInt(56, 63)
            generatePlayer(pos, baseOvr, shirtNumber = idx + 1, random = rng)
        }
    }

    fun generateOpponentClubs(division: Division, seed: Long): List<TeamData> {
        val rng = Random(seed + division.level * 97L)
        val formations = Formation.entries
        val patterns = KitPattern.entries
        val shapes = BadgeShape.entries
        val icons = BadgeIcon.entries

        return rivalClubTemplates.take(7).mapIndexed { idx, (name, code, primary) ->
            val targetMin = division.teamOvrMin
            val targetMax = division.teamOvrMax
            val clubBaseOvr = rng.nextInt(targetMin, targetMax + 1)
            val formation = formations[idx % formations.size]
            val squad = (formation.slots + listOf(
                PlayerPosition.GK, PlayerPosition.CB, PlayerPosition.CM, PlayerPosition.ST, PlayerPosition.LW
            )).mapIndexed { pIdx, pos ->
                generatePlayer(pos, clubBaseOvr + rng.nextInt(-3, 4), pIdx + 1, rng)
            }
            val starterIds = squad.take(11).map { it.id }
            val benchIds = squad.drop(11).map { it.id }

            TeamData(
                id = "ai_${division.name.lowercase()}_$idx",
                identity = ClubIdentity(
                    clubName = name,
                    shortCode = code,
                    badgeShape = shapes[idx % shapes.size],
                    badgeIcon = icons[idx % icons.size],
                    badgePrimaryHex = primary,
                    badgeSecondaryHex = 0xFFFFFFFFL,
                    homeKit = KitDesign(
                        primaryColorHex = primary,
                        secondaryColorHex = 0xFFFFFFFFL,
                        accentColorHex = 0xFFF59E0BL,
                        pattern = patterns[idx % patterns.size]
                    ),
                    awayKit = KitDesign(
                        primaryColorHex = 0xFF1E293BL,
                        secondaryColorHex = primary,
                        accentColorHex = 0xFFFFFFFFL,
                        pattern = KitPattern.SOLID
                    )
                ),
                formation = formation,
                squad = squad,
                startingIds = starterIds,
                benchIds = benchIds
            )
        }
    }

    fun generateTransferListings(division: Division, seed: Long): List<TransferListing> {
        val rng = Random(seed)
        val positions = PlayerPosition.entries
        val sellers = rivalClubTemplates.map { it.first }
        return List(12) { idx ->
            val pos = positions[idx % positions.size]
            val minOvr = (division.teamOvrMin + 2).coerceAtLeast(60)
            val maxOvr = (division.teamOvrMax + 9).coerceAtMost(94)
            val player = generatePlayer(
                position = pos,
                targetOvr = rng.nextInt(minOvr, maxOvr + 1),
                shirtNumber = rng.nextInt(1, 45),
                random = rng
            )
            val price = (player.marketValueCoins * rng.nextDouble(0.95, 1.18)).toInt()
            TransferListing(
                player = player,
                priceCoins = price,
                sellerClub = sellers[rng.nextInt(sellers.size)]
            )
        }
    }
}
