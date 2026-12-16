package com.example.match

import com.example.core.AIDifficulty
import com.example.core.PitchConstants
import com.example.core.Vec3
import com.example.model.Formation
import com.example.model.PlayerPosition
import java.util.EnumMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class AIDecision(
    val moveDirection: Vec3 = Vec3.ZERO,
    val sprint: Boolean = false,
    val action: AIAction = AIAction.NONE,
    val aiState: AIState = AIState.CENTRAL_MID
)

sealed class AIAction {
    data object NONE : AIAction()
    data class Pass(val targetId: String, val targetPos: Vec3, val power: Float, val lofted: Boolean) : AIAction()
    data class Shoot(val targetPos: Vec3, val power: Float, val curve: Float) : AIAction()
    data class Tackle(val slide: Boolean) : AIAction()
    data class GKDive(val diveVelocity: Vec3) : AIAction()
}

/**
 * Precomputed once per simulation tick to avoid O(N^2) filtering and sorting across 22 players.
 */
class FrameTacticalContext(
    val homePlayers: List<PlayerAgent>,
    val awayPlayers: List<PlayerAgent>,
    val owner: PlayerAgent?,
    val homePresserId: String?,
    val homeCoverId: String?,
    val awayPresserId: String?,
    val awayCoverId: String?,
    val closestLooseHomeId: String?,
    val closestLooseAwayId: String?,
    val secondLastHomeX: Float,
    val secondLastAwayX: Float
) {
    companion object {
        fun build(allPlayers: List<PlayerAgent>, ball: BallState): FrameTacticalContext {
            val home = ArrayList<PlayerAgent>(11)
            val away = ArrayList<PlayerAgent>(11)
            var owner: PlayerAgent? = null

            var hBest1Id: String? = null
            var hBest1Dist = Float.MAX_VALUE
            var hBest2Id: String? = null
            var hBest2Dist = Float.MAX_VALUE

            var aBest1Id: String? = null
            var aBest1Dist = Float.MAX_VALUE
            var aBest2Id: String? = null
            var aBest2Dist = Float.MAX_VALUE

            // Track 2 highest X for away (defending +X? Wait: home attacks +X -> away is defending +X -> 2 largest X in away)
            var awayMax1X = Float.NEGATIVE_INFINITY
            var awayMax2X = Float.NEGATIVE_INFINITY
            // Track 2 lowest X for home (away attacks -X -> 2 smallest X in home)
            var homeMin1X = Float.POSITIVE_INFINITY
            var homeMin2X = Float.POSITIVE_INFINITY

            for (p in allPlayers) {
                if (p.sentOff) continue
                if (p.id == ball.ownerId) owner = p
                val d = p.position.horizontalDistanceTo(ball.position)

                if (p.isHome) {
                    home.add(p)
                    val px = p.position.x
                    if (px < homeMin1X) {
                        homeMin2X = homeMin1X
                        homeMin1X = px
                    } else if (px < homeMin2X) {
                        homeMin2X = px
                    }
                    if (p.assignedPosition != PlayerPosition.GK) {
                        if (d < hBest1Dist) {
                            hBest2Dist = hBest1Dist
                            hBest2Id = hBest1Id
                            hBest1Dist = d
                            hBest1Id = p.id
                        } else if (d < hBest2Dist) {
                            hBest2Dist = d
                            hBest2Id = p.id
                        }
                    }
                } else {
                    away.add(p)
                    val px = p.position.x
                    if (px > awayMax1X) {
                        awayMax2X = awayMax1X
                        awayMax1X = px
                    } else if (px > awayMax2X) {
                        awayMax2X = px
                    }
                    if (p.assignedPosition != PlayerPosition.GK) {
                        if (d < aBest1Dist) {
                            aBest2Dist = aBest1Dist
                            aBest2Id = aBest1Id
                            aBest1Dist = d
                            aBest1Id = p.id
                        } else if (d < aBest2Dist) {
                            aBest2Dist = d
                            aBest2Id = p.id
                        }
                    }
                }
            }

            return FrameTacticalContext(
                homePlayers = home,
                awayPlayers = away,
                owner = owner,
                homePresserId = hBest1Id,
                homeCoverId = hBest2Id,
                awayPresserId = aBest1Id,
                awayCoverId = aBest2Id,
                closestLooseHomeId = if (ball.ownerId == null) hBest1Id else null,
                closestLooseAwayId = if (ball.ownerId == null) aBest1Id else null,
                secondLastHomeX = if (homeMin2X.isFinite()) homeMin2X else -40f,
                secondLastAwayX = if (awayMax2X.isFinite()) awayMax2X else 40f
            )
        }
    }
}

/**
 * Tactical Football AI for all 22 players combining Finite State Machines and utility scoring.
 * Zero per-player list/sort allocations during the 60Hz match loop.
 */
class FootballAI(private val random: Random = Random(42)) {

    private val decisionTimers = HashMap<String, Float>(24)

    companion object {
        // Precomputed (subIdx, count) for every slot of every formation
        private val formationSlotMeta: EnumMap<Formation, Array<Pair<Int, Int>>> =
            EnumMap(Formation::class.java)

        init {
            for (formation in Formation.entries) {
                val arr = Array(formation.slots.size) { idx ->
                    val pos = formation.slots[idx]
                    var subIdx = 0
                    var count = 0
                    for (i in formation.slots.indices) {
                        if (formation.slots[i] == pos) {
                            if (i < idx) subIdx++
                            count++
                        }
                    }
                    subIdx to count.coerceAtLeast(1)
                }
                formationSlotMeta[formation] = arr
            }
        }
    }

    fun computeAnchorPosition(
        formation: Formation,
        slotIndex: Int,
        isHome: Boolean,
        ballPos: Vec3,
        teamInPossession: Boolean
    ): Vec3 {
        val posType = formation.slots.getOrElse(slotIndex) { PlayerPosition.CM }
        val meta = formationSlotMeta[formation]
        val (subIdx, count) = if (meta != null && slotIndex in meta.indices) meta[slotIndex] else (0 to 1)

        var baseX = 0f
        var baseZ = 0f
        when (posType) {
            PlayerPosition.GK -> { baseX = -49.5f; baseZ = 0f }
            PlayerPosition.LB -> { baseX = -30f; baseZ = -21f }
            PlayerPosition.RB -> { baseX = -30f; baseZ = 21f }
            PlayerPosition.CB -> {
                baseX = -33f
                baseZ = when (count) {
                    1 -> 0f
                    2 -> if (subIdx == 0) -8.5f else 8.5f
                    else -> (subIdx - 1) * 11f
                }
            }
            PlayerPosition.CDM -> {
                baseX = -16f
                baseZ = if (count == 1) 0f else if (subIdx == 0) -7.5f else 7.5f
            }
            PlayerPosition.CM -> {
                baseX = -2f
                baseZ = if (count == 1) 0f else if (subIdx == 0) -10f else 10f
            }
            PlayerPosition.CAM -> { baseX = 14f; baseZ = 0f }
            PlayerPosition.LW -> { baseX = 22f; baseZ = -20f }
            PlayerPosition.RW -> { baseX = 22f; baseZ = 20f }
            PlayerPosition.ST -> {
                baseX = 31f
                baseZ = if (count == 1) 0f else if (subIdx == 0) -7f else 7f
            }
        }

        val dirSign = if (isHome) 1f else -1f
        val mirroredX = baseX * dirSign
        val mirroredZ = baseZ * dirSign

        val shiftScale = if (posType == PlayerPosition.GK) 0.08f else 0.48f
        val attackPush = if (posType == PlayerPosition.GK) 0f else if (teamInPossession) 8f * dirSign else -6f * dirSign
        val shiftedX = (mirroredX + ballPos.x * shiftScale + attackPush)
            .coerceIn(-PitchConstants.HALF_LENGTH + 2.5f, PitchConstants.HALF_LENGTH - 2.5f)
        val shiftedZ = (mirroredZ + ballPos.z * 0.25f)
            .coerceIn(-PitchConstants.HALF_WIDTH + 2f, PitchConstants.HALF_WIDTH - 2f)

        return Vec3(shiftedX, 0f, shiftedZ)
    }

    fun decide(
        agent: PlayerAgent,
        allPlayers: List<PlayerAgent>,
        ball: BallState,
        formation: Formation,
        difficulty: AIDifficulty,
        dt: Float
    ): AIDecision {
        val ctx = FrameTacticalContext.build(allPlayers, ball)
        return decideWithContext(agent, ctx, ball, formation, difficulty, dt)
    }

    fun decideWithContext(
        agent: PlayerAgent,
        ctx: FrameTacticalContext,
        ball: BallState,
        formation: Formation,
        difficulty: AIDifficulty,
        dt: Float
    ): AIDecision {
        if (agent.sentOff) return AIDecision()

        val teammates = if (agent.isHome) ctx.homePlayers else ctx.awayPlayers
        val opponents = if (agent.isHome) ctx.awayPlayers else ctx.homePlayers
        val owner = ctx.owner
        val teamHasBall = owner?.isHome == agent.isHome

        if (agent.assignedPosition == PlayerPosition.GK) {
            return decideGoalkeeper(agent, teammates, opponents, ball, owner, difficulty)
        }

        val timer = (decisionTimers[agent.id] ?: 0f) - dt
        val canMakeDiscreteAction = timer <= 0f
        if (canMakeDiscreteAction) {
            decisionTimers[agent.id] = difficulty.reactionDelaySec
        }

        val anchor = computeAnchorPosition(
            formation = formation,
            slotIndex = agent.slotIndex,
            isHome = agent.isHome,
            ballPos = ball.position,
            teamInPossession = teamHasBall
        )

        val attackDir = if (agent.isHome) 1f else -1f
        val oppGoal = Vec3(attackDir * PitchConstants.HALF_LENGTH, 0f, 0f)

        // 1. BALL CARRIER FSM
        if (ball.ownerId == agent.id) {
            val distToGoal = agent.position.horizontalDistanceTo(oppGoal)
            var nearestOppDist = 30f
            for (opp in opponents) {
                val d = opp.position.horizontalDistanceTo(agent.position)
                if (d < nearestOppDist) nearestOppDist = d
            }

            if (canMakeDiscreteAction && distToGoal < 26f) {
                val angleClear = abs(agent.position.z) < 18f
                val shootChance = if (distToGoal < 16f) 0.72f else 0.38f
                if (angleClear && random.nextFloat() < shootChance * difficulty.tacticalAwareness) {
                    val targetZ = (random.nextFloat() * 2f - 1f) * (PitchConstants.GOAL_HALF_WIDTH - 0.55f)
                    val spread = (1f - difficulty.shotAccuracy) * 2.6f
                    val aimedTarget = Vec3(
                        oppGoal.x,
                        0f,
                        targetZ + (random.nextFloat() * 2f - 1f) * spread
                    )
                    val power = (0.62f + (1f - distToGoal / 30f) * 0.35f).coerceIn(0.55f, 0.96f)
                    val curve = (random.nextFloat() * 2f - 1f) * 0.55f * difficulty.tacticalAwareness
                    return AIDecision(
                        moveDirection = (aimedTarget - agent.position).horizontalNormalized(),
                        sprint = false,
                        action = AIAction.Shoot(aimedTarget, power, curve),
                        aiState = AIState.BALL_CARRIER
                    )
                }
            }

            if (canMakeDiscreteAction && (nearestOppDist < 4.5f || random.nextFloat() < 0.28f)) {
                val bestTarget = selectBestPassTarget(agent, teammates, opponents, attackDir, difficulty)
                if (bestTarget != null) {
                    val dist = agent.position.horizontalDistanceTo(bestTarget.position)
                    val power = (dist / 36f).coerceIn(0.32f, 0.92f)
                    val lofted = dist > 26f
                    val lead = bestTarget.position + bestTarget.velocity * 0.35f
                    return AIDecision(
                        moveDirection = (lead - agent.position).horizontalNormalized(),
                        sprint = false,
                        action = AIAction.Pass(bestTarget.id, lead, power, lofted),
                        aiState = AIState.BALL_CARRIER
                    )
                }
            }

            val avoidOffset = computeAvoidanceVector(agent.position, opponents)
            val goalDir = (oppGoal - agent.position).horizontalNormalized()
            val dribbleDir = (goalDir + avoidOffset * 0.75f).horizontalNormalized()
            return AIDecision(
                moveDirection = dribbleDir,
                sprint = nearestOppDist > 6f && agent.stamina > 35f,
                action = AIAction.NONE,
                aiState = AIState.BALL_CARRIER
            )
        }

        // 2. ATTACKING SUPPORT FSM
        if (teamHasBall) {
            val closestLooseId = if (agent.isHome) ctx.closestLooseHomeId else ctx.closestLooseAwayId
            if (closestLooseId == agent.id) {
                return AIDecision(
                    moveDirection = (ball.position - agent.position).horizontalNormalized(),
                    sprint = true,
                    aiState = AIState.RECEIVER
                )
            }

            val secondLastOppX = if (agent.isHome) ctx.secondLastAwayX else ctx.secondLastHomeX
            val safeX = if (agent.isHome) {
                min(anchor.x, max(0f, secondLastOppX - 1.2f))
            } else {
                max(anchor.x, min(0f, secondLastOppX + 1.2f))
            }
            val supportTarget = anchor.copy(x = safeX)
            val delta = supportTarget - agent.position
            val dist = delta.horizontalLength()
            val roleState = when (agent.assignedPosition) {
                PlayerPosition.ST -> AIState.STRIKER
                PlayerPosition.LW, PlayerPosition.RW -> AIState.WINGER
                PlayerPosition.LB, PlayerPosition.RB -> AIState.OVERLAPPING_FULLBACK
                PlayerPosition.CDM -> AIState.DEFENSIVE_MID
                else -> AIState.SUPPORT_RUNNER
            }
            return AIDecision(
                moveDirection = if (dist > 1.2f) delta.horizontalNormalized() else Vec3.ZERO,
                sprint = dist > 12f && agent.stamina > 30f,
                aiState = roleState
            )
        }

        // 3. DEFENSIVE FSM
        val presserId = if (agent.isHome) ctx.homePresserId else ctx.awayPresserId
        val coverId = if (agent.isHome) ctx.homeCoverId else ctx.awayCoverId

        if (presserId == agent.id) {
            val interceptTarget = if (ball.ownerId == null) {
                ball.position + ball.velocity * 0.25f
            } else {
                ball.position
            }
            val distToBall = agent.position.horizontalDistanceTo(ball.position)
            val dir = (interceptTarget - agent.position).horizontalNormalized()

            if (canMakeDiscreteAction &&
                owner != null &&
                distToBall < 2.2f &&
                agent.tackleCooldownSec <= 0f &&
                random.nextFloat() < difficulty.defensiveAggression * 0.45f
            ) {
                val useSlide = distToBall > 1.45f && random.nextFloat() < 0.28f
                return AIDecision(
                    moveDirection = dir,
                    sprint = true,
                    action = AIAction.Tackle(slide = useSlide),
                    aiState = AIState.TACKLER
                )
            }

            return AIDecision(
                moveDirection = dir,
                sprint = distToBall > 3.5f && agent.stamina > 20f,
                aiState = AIState.PRESSER
            )
        }

        if (coverId == agent.id) {
            val ownGoal = Vec3(-attackDir * PitchConstants.HALF_LENGTH, 0f, 0f)
            val coverPos = Vec3.lerp(ball.position, ownGoal, 0.28f)
            val delta = coverPos - agent.position
            val dist = delta.horizontalLength()
            return AIDecision(
                moveDirection = if (dist > 1.2f) delta.horizontalNormalized() else Vec3.ZERO,
                sprint = dist > 9f,
                aiState = AIState.COVER_DEFENDER
            )
        }

        val delta = anchor - agent.position
        val dist = delta.horizontalLength()
        return AIDecision(
            moveDirection = if (dist > 1.3f) delta.horizontalNormalized() else Vec3.ZERO,
            sprint = dist > 13f && agent.stamina > 30f,
            aiState = AIState.DEFENSIVE_LINE
        )
    }

    private fun decideGoalkeeper(
        gk: PlayerAgent,
        teammates: List<PlayerAgent>,
        opponents: List<PlayerAgent>,
        ball: BallState,
        owner: PlayerAgent?,
        difficulty: AIDifficulty
    ): AIDecision {
        val homeSign = if (gk.isHome) -1f else 1f
        val goalLineX = homeSign * (PitchConstants.HALF_LENGTH - 1.1f)

        if (ball.ownerId == gk.id) {
            var bestMate: PlayerAgent? = null
            var bestScore = Float.NEGATIVE_INFINITY
            for (mate in teammates) {
                if (mate.id == gk.id) continue
                var oppDist = 20f
                for (opp in opponents) {
                    val d = opp.position.horizontalDistanceTo(mate.position)
                    if (d < oppDist) oppDist = d
                }
                val score = oppDist + (if (gk.isHome) mate.position.x else -mate.position.x) * 0.25f
                if (score > bestScore) {
                    bestScore = score
                    bestMate = mate
                }
            }
            if (bestMate != null) {
                val dist = gk.position.horizontalDistanceTo(bestMate.position)
                return AIDecision(
                    moveDirection = (bestMate.position - gk.position).horizontalNormalized(),
                    action = AIAction.Pass(bestMate.id, bestMate.position, (dist / 42f).coerceIn(0.45f, 0.9f), dist > 22f),
                    aiState = AIState.GK_DISTRIBUTE
                )
            }
        }

        val movingTowardGoal = (gk.isHome && ball.velocity.x < -7.5f) || (!gk.isHome && ball.velocity.x > 7.5f)
        if (movingTowardGoal && ball.ownerId == null && gk.actionTimerSec <= 0f) {
            val dx = goalLineX - ball.position.x
            val timeToLine = if (abs(ball.velocity.x) > 0.1f) dx / ball.velocity.x else 99f
            if (timeToLine in 0.04f..0.75f) {
                val predictedZ = (ball.position.z + ball.velocity.z * timeToLine)
                    .coerceIn(-PitchConstants.GOAL_HALF_WIDTH - 0.5f, PitchConstants.GOAL_HALF_WIDTH + 0.5f)
                val zDiff = predictedZ - gk.position.z
                if (abs(zDiff) > 0.7f && abs(zDiff) < 4.5f) {
                    val diveSpeed = (5.5f + difficulty.gkReactionSpeed * 3.8f)
                    val diveDir = Vec3(0f, 0f, if (zDiff > 0f) 1f else -1f)
                    return AIDecision(
                        moveDirection = diveDir,
                        action = AIAction.GKDive(diveDir * diveSpeed),
                        aiState = AIState.GK_DIVE
                    )
                }
            }
        }

        val distBall = gk.position.horizontalDistanceTo(ball.position)
        val inBox = (gk.isHome && ball.position.x < -36f) || (!gk.isHome && ball.position.x > 36f)
        if (inBox && abs(ball.position.z) < 16f && (owner == null || (owner.isHome != gk.isHome && distBall < 8.5f))) {
            return AIDecision(
                moveDirection = (ball.position - gk.position).horizontalNormalized(),
                sprint = true,
                aiState = AIState.GK_RUSH
            )
        }

        val clampedZ = (ball.position.z * 0.24f)
            .coerceIn(-PitchConstants.GOAL_HALF_WIDTH + 0.6f, PitchConstants.GOAL_HALF_WIDTH - 0.6f)
        val targetPos = Vec3(goalLineX, 0f, clampedZ)
        val delta = targetPos - gk.position
        return AIDecision(
            moveDirection = if (delta.horizontalLength() > 0.25f) delta.horizontalNormalized() else Vec3.ZERO,
            sprint = delta.horizontalLength() > 2.2f,
            aiState = AIState.GK_POSITION
        )
    }

    private fun selectBestPassTarget(
        carrier: PlayerAgent,
        teammates: List<PlayerAgent>,
        opponents: List<PlayerAgent>,
        attackDir: Float,
        difficulty: AIDifficulty
    ): PlayerAgent? {
        var best: PlayerAgent? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for (mate in teammates) {
            if (mate.id == carrier.id || mate.assignedPosition == PlayerPosition.GK) continue
            val dist = carrier.position.horizontalDistanceTo(mate.position)
            if (dist < 4f || dist > 38f) continue

            val forwardGain = (mate.position.x - carrier.position.x) * attackDir
            var nearestDef = 15f
            for (opp in opponents) {
                val d = opp.position.horizontalDistanceTo(mate.position)
                if (d < nearestDef) nearestDef = d
            }
            val laneClear = isPassingLaneClear(carrier.position, mate.position, opponents)
            val laneBonus = if (laneClear) 12f else -10f
            val score = forwardGain * 0.7f + nearestDef * 1.1f + laneBonus - dist * 0.2f +
                (random.nextFloat() - 0.5f) * (1f - difficulty.tacticalAwareness) * 14f
            if (score > bestScore) {
                bestScore = score
                best = mate
            }
        }
        return best
    }

    private fun isPassingLaneClear(from: Vec3, to: Vec3, opponents: List<PlayerAgent>): Boolean {
        val seg = (to - from).flat()
        val lenSq = seg.horizontalLengthSquared()
        if (lenSq < 1e-4f) return true
        for (opp in opponents) {
            val rel = (opp.position - from).flat()
            val proj = (rel.x * seg.x + rel.z * seg.z) / lenSq
            if (proj in 0.1f..0.95f) {
                val closest = from + seg * proj
                if (closest.horizontalDistanceTo(opp.position) < 2.2f) return false
            }
        }
        return true
    }

    private fun computeAvoidanceVector(pos: Vec3, opponents: List<PlayerAgent>): Vec3 {
        var avoidX = 0f
        var avoidZ = 0f
        for (opp in opponents) {
            val d = pos.horizontalDistanceTo(opp.position)
            if (d in 0.1f..5.5f) {
                val n = (pos - opp.position).horizontalNormalized()
                val w = (5.5f - d) / 5.5f
                avoidX += n.x * w
                avoidZ += n.z * w
            }
        }
        return Vec3(avoidX, 0f, avoidZ)
    }
}
