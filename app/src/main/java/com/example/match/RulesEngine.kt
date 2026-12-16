package com.example.match

import com.example.core.PitchConstants
import com.example.core.Vec3
import com.example.model.MatchEvent
import com.example.model.MatchEventType
import com.example.model.MatchPhase
import com.example.model.MatchState
import com.example.model.OffsideReplayLine
import com.example.model.RestartType
import kotlin.math.abs

data class OffsideSnapshot(
    val active: Boolean = false,
    val attackingIsHome: Boolean = true,
    val offsideLineX: Float = 0f,
    val flaggedPlayerIds: Set<String> = emptySet(),
    val flaggedPositionsX: Map<String, Float> = emptyMap()
)

sealed class RuleOutcome {
    data object None : RuleOutcome()
    data class GoalScored(val scoringIsHome: Boolean, val scorerName: String) : RuleOutcome()
    data class OutOfBounds(val restartType: RestartType, val restartIsHome: Boolean, val position: Vec3) : RuleOutcome()
    data class OffsideCalled(val offendingIsHome: Boolean, val playerName: String, val position: Vec3, val line: OffsideReplayLine) : RuleOutcome()
    data class FoulCalled(
        val foulingIsHome: Boolean,
        val offenderId: String,
        val offenderName: String,
        val restartType: RestartType,
        val position: Vec3,
        val yellowCard: Boolean,
        val redCard: Boolean
    ) : RuleOutcome()
}

/**
 * Pure, testable football rules engine:
 * - Goals (registered once per play)
 * - Throw-ins, Corners, Goal kicks
 * - Offside detection (tracks ball X & 2nd-last opponent X at pass moment; excludes own-half & restarts)
 * - Fouls, Yellow/Red cards, Direct free kicks & Penalties
 * - Match clock, Half-time, Full-time, Extra Time & Penalty Shootout transitions
 */
class RulesEngine {

    private var offsideSnapshot = OffsideSnapshot()
    private var goalRegisteredThisPlay = false

    fun resetPlayFlags() {
        offsideSnapshot = OffsideSnapshot()
        goalRegisteredThisPlay = false
    }

    fun onPassPlayed(
        passer: PlayerAgent,
        ballPosition: Vec3,
        allPlayers: List<PlayerAgent>,
        restartType: RestartType
    ) {
        // Offside cannot occur directly from throw-in, corner kick, or goal kick
        if (restartType == RestartType.THROW_IN ||
            restartType == RestartType.CORNER_KICK ||
            restartType == RestartType.GOAL_KICK
        ) {
            offsideSnapshot = OffsideSnapshot()
            return
        }

        val attackDir = if (passer.isHome) 1f else -1f
        val opponents = allPlayers.filter { it.isHome != passer.isHome && !it.sentOff }
        if (opponents.size < 2) {
            offsideSnapshot = OffsideSnapshot()
            return
        }

        // Second-last opponent X along attacking direction
        val sortedOppX = if (passer.isHome) {
            opponents.map { it.position.x }.sortedDescending()
        } else {
            opponents.map { it.position.x }.sorted()
        }
        val secondLastOppX = sortedOppX[1]
        // Offside line cannot be inside own half (0f) or behind the ball
        val referenceLineX = if (passer.isHome) {
            maxOf(0f, ballPosition.x, secondLastOppX)
        } else {
            minOf(0f, ballPosition.x, secondLastOppX)
        }

        val flagged = mutableSetOf<String>()
        val flaggedPos = mutableMapOf<String, Float>()
        for (teammate in allPlayers) {
            if (teammate.isHome == passer.isHome && teammate.id != passer.id && !teammate.sentOff) {
                val inOpponentHalf = if (passer.isHome) teammate.position.x > 0.05f else teammate.position.x < -0.05f
                val aheadOfLine = if (passer.isHome) {
                    teammate.position.x > referenceLineX + 0.25f
                } else {
                    teammate.position.x < referenceLineX - 0.25f
                }
                if (inOpponentHalf && aheadOfLine && attackDir != 0f) {
                    flagged.add(teammate.id)
                    flaggedPos[teammate.id] = teammate.position.x
                }
            }
        }

        offsideSnapshot = if (flagged.isNotEmpty()) {
            OffsideSnapshot(
                active = true,
                attackingIsHome = passer.isHome,
                offsideLineX = referenceLineX,
                flaggedPlayerIds = flagged,
                flaggedPositionsX = flaggedPos
            )
        } else {
            OffsideSnapshot()
        }
    }

    fun checkPlayerInvolvementForOffside(receiver: PlayerAgent): RuleOutcome {
        if (!offsideSnapshot.active) return RuleOutcome.None
        if (receiver.isHome != offsideSnapshot.attackingIsHome) {
            // Opponent played/intercepted ball -> reset offside phase
            offsideSnapshot = OffsideSnapshot()
            return RuleOutcome.None
        }
        if (receiver.id in offsideSnapshot.flaggedPlayerIds) {
            val attackerX = offsideSnapshot.flaggedPositionsX[receiver.id] ?: receiver.position.x
            val line = OffsideReplayLine(
                lineX = offsideSnapshot.offsideLineX,
                attackerX = attackerX,
                active = true
            )
            val snapAttackHome = offsideSnapshot.attackingIsHome
            offsideSnapshot = OffsideSnapshot()
            return RuleOutcome.OffsideCalled(
                offendingIsHome = snapAttackHome,
                playerName = receiver.data.name,
                position = receiver.position.flat(),
                line = line
            )
        }
        offsideSnapshot = OffsideSnapshot()
        return RuleOutcome.None
    }

    fun evaluateBallBoundary(ball: BallState, allPlayers: List<PlayerAgent>): RuleOutcome {
        val p = ball.position
        val lastTouchHome = ball.lastTouchIsHome
        val lastTouchName = allPlayers.firstOrNull { it.id == ball.lastTouchPlayerId }?.data?.name
            ?: if (lastTouchHome) "Home Striker" else "Away Striker"

        // Goal check: strictly within goal width and under crossbar, past goal line
        val inGoalMouth = abs(p.z) < (PitchConstants.GOAL_HALF_WIDTH - PitchConstants.BALL_RADIUS * 0.5f) &&
            p.y < (PitchConstants.GOAL_HEIGHT - PitchConstants.BALL_RADIUS * 0.2f)

        if (!goalRegisteredThisPlay && inGoalMouth) {
            if (p.x > PitchConstants.HALF_LENGTH + PitchConstants.BALL_RADIUS) {
                goalRegisteredThisPlay = true
                return RuleOutcome.GoalScored(scoringIsHome = true, scorerName = lastTouchName)
            }
            if (p.x < -PitchConstants.HALF_LENGTH - PitchConstants.BALL_RADIUS) {
                goalRegisteredThisPlay = true
                return RuleOutcome.GoalScored(scoringIsHome = false, scorerName = lastTouchName)
            }
        }

        // Touchline -> Throw-in
        if (abs(p.z) > PitchConstants.HALF_WIDTH + PitchConstants.BALL_RADIUS) {
            val throwZ = if (p.z > 0f) PitchConstants.HALF_WIDTH - 0.3f else -PitchConstants.HALF_WIDTH + 0.3f
            val throwX = p.x.coerceIn(-PitchConstants.HALF_LENGTH + 1f, PitchConstants.HALF_LENGTH - 1f)
            return RuleOutcome.OutOfBounds(
                restartType = RestartType.THROW_IN,
                restartIsHome = !lastTouchHome,
                position = Vec3(throwX, 0f, throwZ)
            )
        }

        // Goal-line out (non-goal) -> Corner kick or Goal kick
        if (p.x > PitchConstants.HALF_LENGTH + PitchConstants.BALL_RADIUS) {
            // Ball went out past Away's goal line (+X)
            return if (lastTouchHome) {
                // Attacking team touched last -> Away Goal Kick
                RuleOutcome.OutOfBounds(
                    restartType = RestartType.GOAL_KICK,
                    restartIsHome = false,
                    position = Vec3(PitchConstants.HALF_LENGTH - PitchConstants.GOAL_AREA_LENGTH, 0f, 0f)
                )
            } else {
                // Defending team touched last -> Home Corner Kick
                val cornerZ = if (p.z >= 0f) PitchConstants.HALF_WIDTH - 0.5f else -PitchConstants.HALF_WIDTH + 0.5f
                RuleOutcome.OutOfBounds(
                    restartType = RestartType.CORNER_KICK,
                    restartIsHome = true,
                    position = Vec3(PitchConstants.HALF_LENGTH - 0.5f, 0f, cornerZ)
                )
            }
        }

        if (p.x < -PitchConstants.HALF_LENGTH - PitchConstants.BALL_RADIUS) {
            // Ball went out past Home's goal line (-X)
            return if (!lastTouchHome) {
                // Away touched last -> Home Goal Kick
                RuleOutcome.OutOfBounds(
                    restartType = RestartType.GOAL_KICK,
                    restartIsHome = true,
                    position = Vec3(-PitchConstants.HALF_LENGTH + PitchConstants.GOAL_AREA_LENGTH, 0f, 0f)
                )
            } else {
                // Home touched last -> Away Corner Kick
                val cornerZ = if (p.z >= 0f) PitchConstants.HALF_WIDTH - 0.5f else -PitchConstants.HALF_WIDTH + 0.5f
                RuleOutcome.OutOfBounds(
                    restartType = RestartType.CORNER_KICK,
                    restartIsHome = false,
                    position = Vec3(-PitchConstants.HALF_LENGTH + 0.5f, 0f, cornerZ)
                )
            }
        }

        return RuleOutcome.None
    }

    fun evaluateTackleFoul(
        tackler: PlayerAgent,
        victim: PlayerAgent,
        isSlideTackle: Boolean,
        wonBallCleanly: Boolean,
        foulRoll: Float
    ): RuleOutcome {
        if (wonBallCleanly) return RuleOutcome.None
        val threshold = if (isSlideTackle) 0.42f else 0.16f
        if (foulRoll > threshold) return RuleOutcome.None

        // Determine if inside victim's attacking penalty area (tackler's defending box)
        val inTacklerBox = if (tackler.isHome) {
            victim.position.x < -(PitchConstants.HALF_LENGTH - PitchConstants.PENALTY_AREA_LENGTH) &&
                abs(victim.position.z) <= PitchConstants.PENALTY_AREA_HALF_WIDTH
        } else {
            victim.position.x > (PitchConstants.HALF_LENGTH - PitchConstants.PENALTY_AREA_LENGTH) &&
                abs(victim.position.z) <= PitchConstants.PENALTY_AREA_HALF_WIDTH
        }

        val restartType = if (inTacklerBox) RestartType.PENALTY_KICK else RestartType.DIRECT_FREE_KICK
        val restartPos = if (inTacklerBox) {
            val spotX = if (tackler.isHome) -PitchConstants.PENALTY_SPOT_X else PitchConstants.PENALTY_SPOT_X
            Vec3(spotX, 0f, 0f)
        } else {
            victim.position.flat()
        }

        val isRedDirect = isSlideTackle && foulRoll < 0.06f
        val isYellow = !isRedDirect && (isSlideTackle && foulRoll < 0.24f || tackler.yellowCards == 1 && foulRoll < 0.18f)
        val totalRed = isRedDirect || (isYellow && tackler.yellowCards >= 1)

        return RuleOutcome.FoulCalled(
            foulingIsHome = tackler.isHome,
            offenderId = tackler.id,
            offenderName = tackler.data.name,
            restartType = restartType,
            position = restartPos,
            yellowCard = isYellow && !totalRed,
            redCard = totalRed
        )
    }

    fun advanceMatchClock(state: MatchState, dt: Float): MatchState {
        if (state.phase == MatchPhase.HALF_TIME ||
            state.phase == MatchPhase.FULL_TIME ||
            state.phase == MatchPhase.PENALTY_SHOOTOUT
        ) {
            return state
        }

        if (state.phase == MatchPhase.PRE_KICKOFF) {
            val nextBanner = (state.bannerTimerSec - dt).coerceAtLeast(0f)
            return if (nextBanner <= 0f) {
                state.copy(phase = MatchPhase.FIRST_HALF, bannerTimerSec = 0f, bannerText = "")
            } else {
                state.copy(bannerTimerSec = nextBanner)
            }
        }

        val newElapsed = state.halfElapsedSec + dt
        val halfDur = state.halfDurationSec.coerceAtLeast(15f)
        val progress = (newElapsed / halfDur).coerceIn(0f, 1f)

        val minute = when (state.phase) {
            MatchPhase.FIRST_HALF -> (progress * 45f).toInt().coerceIn(0, 45)
            MatchPhase.SECOND_HALF -> 45 + (progress * 45f).toInt().coerceIn(0, 45)
            MatchPhase.EXTRA_TIME_1 -> 90 + (progress * 15f).toInt().coerceIn(0, 15)
            MatchPhase.EXTRA_TIME_2 -> 105 + (progress * 15f).toInt().coerceIn(0, 15)
            else -> state.matchMinute
        }

        if (newElapsed < halfDur) {
            return state.copy(
                halfElapsedSec = newElapsed,
                matchMinute = minute,
                bannerTimerSec = (state.bannerTimerSec - dt).coerceAtLeast(0f)
            )
        }

        // End of period transition
        return when (state.phase) {
            MatchPhase.FIRST_HALF -> state.copy(
                phase = MatchPhase.HALF_TIME,
                halfElapsedSec = 0f,
                matchMinute = 45,
                bannerText = "HALF-TIME",
                bannerTimerSec = 2.5f
            )

            MatchPhase.SECOND_HALF -> {
                if (state.allowExtraTimeAndPenalties && state.homeScore == state.awayScore) {
                    state.copy(
                        phase = MatchPhase.EXTRA_TIME_1,
                        halfElapsedSec = 0f,
                        halfDurationSec = halfDur * 0.35f,
                        matchMinute = 90,
                        restartType = RestartType.KICK_OFF,
                        restartIsHome = true,
                        restartPosition = Vec3.ZERO,
                        bannerText = "EXTRA TIME",
                        bannerTimerSec = 2.2f
                    )
                } else {
                    state.copy(
                        phase = MatchPhase.FULL_TIME,
                        halfElapsedSec = halfDur,
                        matchMinute = 90,
                        bannerText = "FULL-TIME",
                        bannerTimerSec = 3.0f
                    )
                }
            }

            MatchPhase.EXTRA_TIME_1 -> state.copy(
                phase = MatchPhase.EXTRA_TIME_2,
                halfElapsedSec = 0f,
                matchMinute = 105,
                restartType = RestartType.KICK_OFF,
                restartIsHome = false,
                restartPosition = Vec3.ZERO,
                bannerText = "ET 2ND HALF",
                bannerTimerSec = 1.8f
            )

            MatchPhase.EXTRA_TIME_2 -> {
                if (state.homeScore == state.awayScore) {
                    state.copy(
                        phase = MatchPhase.PENALTY_SHOOTOUT,
                        matchMinute = 120,
                        bannerText = "PENALTIES!",
                        bannerTimerSec = 2.5f
                    )
                } else {
                    state.copy(
                        phase = MatchPhase.FULL_TIME,
                        matchMinute = 120,
                        bannerText = "FULL-TIME (AET)",
                        bannerTimerSec = 3.0f
                    )
                }
            }

            else -> state
        }
    }

    fun appendEvent(state: MatchState, event: MatchEvent): MatchState =
        state.copy(events = state.events + event)
}
