package com.example

import com.example.career.SquadGenerator
import com.example.core.AIDifficulty
import com.example.core.PitchConstants
import com.example.core.Vec3
import com.example.match.BallState
import com.example.match.FootballAI
import com.example.match.MatchEngine
import com.example.match.PlayerAgent
import com.example.match.RuleOutcome
import com.example.match.RulesEngine
import com.example.match.UserMatchInput
import com.example.model.ClubIdentity
import com.example.model.Division
import com.example.model.MatchPhase
import com.example.model.MatchState
import com.example.model.PlayerData
import com.example.model.PlayerPosition
import com.example.model.RestartType
import com.example.model.TeamData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchRulesAndAITest {

    private fun testTeam(idPrefix: String, seed: Long): TeamData {
        val squad = SquadGenerator.generateStartingSquad(seed)
        return TeamData(
            id = idPrefix,
            identity = ClubIdentity(clubName = "Club $idPrefix", shortCode = idPrefix.take(3).uppercase()),
            squad = squad,
            startingIds = squad.take(11).map { it.id },
            benchIds = squad.drop(11).map { it.id }
        )
    }

    @Test
    fun `goal is registered strictly once per play`() {
        val rules = RulesEngine()
        val players = listOf(
            PlayerAgent("h1", PlayerData(name = "Striker"), isHome = true, slotIndex = 9, assignedPosition = PlayerPosition.ST)
        )
        val ballInGoal = BallState(
            position = Vec3(PitchConstants.HALF_LENGTH + 0.5f, 1.0f, 0f),
            lastTouchPlayerId = "h1",
            lastTouchIsHome = true
        )
        val first = rules.evaluateBallBoundary(ballInGoal, players)
        val second = rules.evaluateBallBoundary(ballInGoal, players)

        assertTrue(first is RuleOutcome.GoalScored)
        assertTrue(second !is RuleOutcome.GoalScored)
    }

    @Test
    fun `offside flags forward attacker past second last defender and ignores throw-ins`() {
        val rules = RulesEngine()
        val passer = PlayerAgent("h_mid", PlayerData(name = "Passer"), true, 6, PlayerPosition.CM, position = Vec3(10f, 0f, 0f))
        val attacker = PlayerAgent("h_st", PlayerData(name = "Attacker"), true, 9, PlayerPosition.ST, position = Vec3(35f, 0f, 2f))
        val oppGk = PlayerAgent("a_gk", PlayerData(name = "Opp GK"), false, 0, PlayerPosition.GK, position = Vec3(50f, 0f, 0f))
        val oppDef = PlayerAgent("a_cb", PlayerData(name = "Opp CB"), false, 2, PlayerPosition.CB, position = Vec3(28f, 0f, 0f))
        val all = listOf(passer, attacker, oppGk, oppDef)

        // Open play pass -> attacker at X=35 is ahead of 2nd-last opponent (X=28) and ball (X=10)
        rules.onPassPlayed(passer, Vec3(10f, 0f, 0f), all, RestartType.NONE)
        val outcome = rules.checkPlayerInvolvementForOffside(attacker)
        assertTrue("Expected offside call", outcome is RuleOutcome.OffsideCalled)

        // Throw-in pass -> offside cannot occur
        rules.onPassPlayed(passer, Vec3(10f, 0f, 34f), all, RestartType.THROW_IN)
        val throwInOutcome = rules.checkPlayerInvolvementForOffside(attacker)
        assertTrue("Throw-in must not trigger offside", throwInOutcome is RuleOutcome.None)
    }

    @Test
    fun `foul inside penalty box awards penalty and second yellow issues red card`() {
        val rules = RulesEngine()
        val tackler = PlayerAgent("h_cb", PlayerData(name = "Defender"), isHome = true, slotIndex = 2, assignedPosition = PlayerPosition.CB, yellowCards = 1)
        val victim = PlayerAgent("a_st", PlayerData(name = "Attacker"), isHome = false, slotIndex = 9, assignedPosition = PlayerPosition.ST, position = Vec3(-45f, 0f, 2f))

        val outcome = rules.evaluateTackleFoul(tackler, victim, isSlideTackle = true, wonBallCleanly = false, foulRoll = 0.12f)
        assertTrue(outcome is RuleOutcome.FoulCalled)
        val foul = outcome as RuleOutcome.FoulCalled
        assertEquals(RestartType.PENALTY_KICK, foul.restartType)
        assertTrue("2nd yellow should result in red card", foul.redCard)
    }

    @Test
    fun `match clock advances cleanly through halves and extra time`() {
        val rules = RulesEngine()
        var state = MatchState(phase = MatchPhase.FIRST_HALF, halfDurationSec = 45f, allowExtraTimeAndPenalties = true)
        state = rules.advanceMatchClock(state, 46f)
        assertEquals(MatchPhase.HALF_TIME, state.phase)

        state = state.copy(phase = MatchPhase.SECOND_HALF, halfElapsedSec = 0f)
        state = rules.advanceMatchClock(state, 46f)
        assertEquals(MatchPhase.EXTRA_TIME_1, state.phase)
    }

    @Test
    fun `AI players stay inside pitch bounds and GK tracks shot`() {
        val home = testTeam("home", 11L)
        val away = SquadGenerator.generateOpponentClubs(Division.AMATEUR, 22L).first()
        val engine = MatchEngine(home, away, AIDifficulty.PROFESSIONAL)

        repeat(180) {
            engine.step(1f / 60f, UserMatchInput(moveX = 0.8f, moveZ = 0.1f, sprint = true))
        }

        for (p in engine.players) {
            assertTrue(p.position.x in (-PitchConstants.HALF_LENGTH - 3f)..(PitchConstants.HALF_LENGTH + 3f))
            assertTrue(p.position.z in (-PitchConstants.HALF_WIDTH - 3f)..(PitchConstants.HALF_WIDTH + 3f))
        }

        val ai = FootballAI()
        val gk = engine.players.first { !it.isHome && it.assignedPosition == PlayerPosition.GK }
        val fastShot = BallState(position = Vec3(36f, 1.0f, 0f), velocity = Vec3(24f, 0.5f, 2.2f))
        val gkDecision = ai.decide(gk, engine.players, fastShot, away.formation, AIDifficulty.ELITE, 0.016f)
        assertTrue(gkDecision.aiState.name.startsWith("GK_"))
    }
}
