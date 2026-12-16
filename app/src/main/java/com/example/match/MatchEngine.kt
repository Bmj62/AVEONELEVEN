package com.example.match

import com.example.core.AIDifficulty
import com.example.core.PitchConstants
import com.example.core.SoundEngine
import com.example.core.Vec3
import com.example.model.Formation
import com.example.model.MatchEvent
import com.example.model.MatchEventType
import com.example.model.MatchPhase
import com.example.model.MatchState
import com.example.model.OffsideReplayLine
import com.example.model.PlayerPosition
import com.example.model.RestartType
import com.example.model.TeamData
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

data class UserMatchInput(
    val moveX: Float = 0f,
    val moveZ: Float = 0f,
    val sprint: Boolean = false,
    val passQueued: Boolean = false,
    val passCharge: Float = 0.5f,
    val crossQueued: Boolean = false,
    val crossCharge: Float = 0.6f,
    val shootQueued: Boolean = false,
    val shootCharge: Float = 0.7f,
    val curveSwipe: Float = 0f,
    val switchQueued: Boolean = false
)

/**
 * Complete fixed-timestep 11-vs-11 football match simulation engine.
 * Coordinates BallPhysics, PlayerMovementSystem, FootballAI, RulesEngine, and user controls.
 */
class MatchEngine(
    private val homeTeam: TeamData,
    private val awayTeam: TeamData,
    private val difficulty: AIDifficulty = AIDifficulty.AMATEUR,
    halfDurationSec: Float = 90f,
    isCareerFixture: Boolean = false,
    isCupMatch: Boolean = false,
    allowExtraTimeAndPenalties: Boolean = false,
    private val soundEngine: SoundEngine? = null,
    private val random: Random = Random(System.currentTimeMillis())
) {
    val ballPhysics = BallPhysics()
    val rulesEngine = RulesEngine()
    val footballAI = FootballAI(random)

    var state: MatchState = MatchState(
        isCareerFixture = isCareerFixture,
        isCupMatch = isCupMatch,
        allowExtraTimeAndPenalties = allowExtraTimeAndPenalties,
        halfDurationSec = halfDurationSec,
        commentaryText = "${homeTeam.identity.clubName} vs ${awayTeam.identity.clubName} — Kick-off!"
    )
        private set

    var players: List<PlayerAgent> = emptyList()
        private set

    var controlledHomePlayerId: String? = null
        private set

    private var restartHoldTimerSec = 0f
    private var celebrationTimerSec = 0f
    private var possessionTickCounter = 0

    init {
        initializeTeams()
        setupKickOff(homeKickOff = true)
    }

    private fun initializeTeams() {
        val homeStarters = homeTeam.startingPlayers()
        val awayStarters = awayTeam.startingPlayers()
        val list = mutableListOf<PlayerAgent>()

        homeStarters.forEachIndexed { idx, player ->
            val slotPos = homeTeam.formation.slots.getOrElse(idx) { player.position }
            list.add(
                PlayerAgent(
                    id = player.id,
                    data = player,
                    isHome = true,
                    slotIndex = idx,
                    assignedPosition = slotPos,
                    facingYaw = 0f
                )
            )
        }

        awayStarters.forEachIndexed { idx, player ->
            val slotPos = awayTeam.formation.slots.getOrElse(idx) { player.position }
            list.add(
                PlayerAgent(
                    id = player.id,
                    data = player,
                    isHome = false,
                    slotIndex = idx,
                    assignedPosition = slotPos,
                    facingYaw = PI.toFloat()
                )
            )
        }

        players = list
        controlledHomePlayerId = list.lastOrNull { it.isHome && it.assignedPosition != PlayerPosition.GK }?.id
    }

    fun setupKickOff(homeKickOff: Boolean) {
        rulesEngine.resetPlayFlags()
        ballPhysics.reset(Vec3.ZERO)
        restartHoldTimerSec = 0.6f
        state = state.copy(
            restartType = RestartType.KICK_OFF,
            restartIsHome = homeKickOff,
            restartPosition = Vec3.ZERO,
            offsideLine = OffsideReplayLine(0f, 0f, false)
        )
        positionPlayersForRestart(RestartType.KICK_OFF, homeKickOff, Vec3.ZERO)
        soundEngine?.playWhistle(longBlast = false)
    }

    fun resumeSecondHalf() {
        if (state.phase != MatchPhase.HALF_TIME) return
        state = state.copy(
            phase = MatchPhase.SECOND_HALF,
            halfElapsedSec = 0f,
            bannerText = "2ND HALF",
            bannerTimerSec = 2.0f,
            commentaryText = "Second half underway!"
        )
        setupKickOff(homeKickOff = false)
    }

    fun substituteHomePlayer(outPlayerId: String, inPlayerData: com.example.model.PlayerData): Boolean {
        val idx = players.indexOfFirst { it.id == outPlayerId && it.isHome }
        if (idx < 0) return false
        val old = players[idx]
        val sub = PlayerAgent(
            id = inPlayerData.id,
            data = inPlayerData,
            isHome = true,
            slotIndex = old.slotIndex,
            assignedPosition = old.assignedPosition,
            position = old.position,
            facingYaw = old.facingYaw,
            stamina = inPlayerData.currentFitness,
            isUserControlled = old.isUserControlled
        )
        val mutable = players.toMutableList()
        mutable[idx] = sub
        players = mutable
        if (controlledHomePlayerId == outPlayerId) {
            controlledHomePlayerId = sub.id
        }
        state = rulesEngine.appendEvent(
            state,
            MatchEvent(state.matchMinute, MatchEventType.SUBSTITUTION, true, inPlayerData.name, "Replaces ${old.data.name}")
        ).copy(commentaryText = "Substitution: ${inPlayerData.name} replaces ${old.data.name}.")
        return true
    }

    fun executePenaltyShootoutRound(userDirectionIndex: Int) {
        if (state.phase != MatchPhase.PENALTY_SHOOTOUT) return
        val round = state.penaltyRound + 1
        // User kick (Home) vs Away GK AI
        val gkGuess = random.nextInt(0, 3)
        val userScored = (userDirectionIndex != gkGuess && random.nextFloat() < 0.88f) ||
            (userDirectionIndex == gkGuess && random.nextFloat() < 0.25f)

        // Away kick vs Home GK
        val awayAim = random.nextInt(0, 3)
        val homeGkGuess = random.nextInt(0, 3)
        val awayScored = (awayAim != homeGkGuess && random.nextFloat() < (0.68f + difficulty.shotAccuracy * 0.2f))

        val nextHomePen = state.penaltyHomeScore + if (userScored) 1 else 0
        val nextAwayPen = state.penaltyAwayScore + if (awayScored) 1 else 0

        val decided = (round >= 5 && nextHomePen != nextAwayPen) ||
            (round < 5 && (nextHomePen - nextAwayPen > (5 - round) || nextAwayPen - nextHomePen > (5 - round)))

        state = state.copy(
            penaltyRound = round,
            penaltyHomeScore = nextHomePen,
            penaltyAwayScore = nextAwayPen,
            phase = if (decided) MatchPhase.FULL_TIME else MatchPhase.PENALTY_SHOOTOUT,
            bannerText = if (decided) "FULL-TIME (PENS)" else "PENS $nextHomePen - $nextAwayPen",
            bannerTimerSec = 2.5f,
            commentaryText = "Round $round: Home ${if (userScored) "SCORES!" else "SAVED!"} | Away ${if (awayScored) "SCORES!" else "SAVED!"}"
        )
        if (userScored) soundEngine?.playGoalRoar() else soundEngine?.playWhistle()
    }

    fun step(dt: Float, userInput: UserMatchInput) {
        if (state.phase == MatchPhase.HALF_TIME ||
            state.phase == MatchPhase.FULL_TIME ||
            state.phase == MatchPhase.PENALTY_SHOOTOUT
        ) {
            return
        }

        // Handle post-goal celebration timer before kick-off
        if (celebrationTimerSec > 0f) {
            celebrationTimerSec = max(0f, celebrationTimerSec - dt)
            players = players.map { p ->
                if (p.actionState == PlayerActionState.CELEBRATE) {
                    p.copy(animPhase = p.animPhase + dt * 9f)
                } else p
            }
            if (celebrationTimerSec <= 0f) {
                setupKickOff(homeKickOff = !ballPhysics.state.lastTouchIsHome)
            }
            return
        }

        // Advance clock
        val prevPhase = state.phase
        state = rulesEngine.advanceMatchClock(state, dt)
        if (state.phase != prevPhase &&
            (state.phase == MatchPhase.HALF_TIME || state.phase == MatchPhase.FULL_TIME)
        ) {
            soundEngine?.playWhistle(longBlast = true)
            return
        }
        if (state.phase == MatchPhase.PRE_KICKOFF) return

        // Restart hold pause (throw-in, corner, free kick, penalty)
        if (restartHoldTimerSec > 0f) {
            restartHoldTimerSec = max(0f, restartHoldTimerSec - dt)
            if (restartHoldTimerSec <= 0f && state.restartType != RestartType.NONE) {
                executeRestartPlay()
            }
            return
        }

        // Switch controlled player if requested or if a teammate gains possession
        val ballOwner = players.firstOrNull { it.id == ballPhysics.state.ownerId }
        if (ballOwner != null && ballOwner.isHome && ballOwner.id != controlledHomePlayerId) {
            controlledHomePlayerId = ballOwner.id
        } else if (userInput.switchQueued && (ballOwner == null || !ballOwner.isHome)) {
            switchToBestDefender()
        }

        // Step players (User controlled + 21 AI agents) using shared frame tactical context
        val tacticalCtx = FrameTacticalContext.build(players, ballPhysics.state)
        val updatedPlayers = ArrayList<PlayerAgent>(players.size)
        for (agent in players) {
            if (agent.sentOff) {
                updatedPlayers.add(agent)
                continue
            }
            if (agent.id == controlledHomePlayerId) {
                updatedPlayers.add(stepUserPlayer(agent, userInput, dt))
            } else {
                updatedPlayers.add(stepAIPlayer(agent, tacticalCtx, dt))
            }
        }

        players = PlayerMovementSystem.applySoftSeparation(updatedPlayers)

        // Update ball attached to owner, or step free ball physics
        val currentOwner = players.firstOrNull { it.id == ballPhysics.state.ownerId }
        if (currentOwner != null) {
            val dribbleOffset = Vec3.fromYaw(currentOwner.facingYaw, 0.56f)
            ballPhysics.attachToOwner(
                playerId = currentOwner.id,
                isHome = currentOwner.isHome,
                position = currentOwner.position + dribbleOffset,
                playerVelocity = currentOwner.velocity
            )
            // Keep ball inside pitch while dribbling
            if (abs(ballPhysics.state.position.z) > PitchConstants.HALF_WIDTH ||
                abs(ballPhysics.state.position.x) > PitchConstants.HALF_LENGTH
            ) {
                ballPhysics.clearOwner()
            }
        } else {
            val collision = ballPhysics.step(dt)
            when (collision) {
                BallCollisionEvent.POST_HIT -> {
                    soundEngine?.playPostClang()
                    state = state.copy(commentaryText = "OFF THE WOODWORK!")
                }
                BallCollisionEvent.NET_HIT -> soundEngine?.playNetSwish()
                else -> {}
            }
            attemptBallPickupOrInterception()
        }

        // Possession stats tracking
        possessionTickCounter++
        if (possessionTickCounter % 6 == 0) {
            val ownerHome = currentOwner?.isHome ?: ballPhysics.state.lastTouchIsHome
            val st = state.stats
            state = state.copy(
                stats = if (ownerHome) st.copy(homePossessionTicks = st.homePossessionTicks + 1)
                else st.copy(awayPossessionTicks = st.awayPossessionTicks + 1)
            )
        }

        // Evaluate boundary & goal rules
        if (ballPhysics.state.ownerId == null) {
            when (val rule = rulesEngine.evaluateBallBoundary(ballPhysics.state, players)) {
                is RuleOutcome.GoalScored -> handleGoal(rule.scoringIsHome, rule.scorerName)
                is RuleOutcome.OutOfBounds -> handleRestart(rule.restartType, rule.restartIsHome, rule.position)
                else -> {}
            }
        }
    }

    private fun stepUserPlayer(agent: PlayerAgent, input: UserMatchInput, dt: Float): PlayerAgent {
        val dir = Vec3(input.moveX, 0f, input.moveZ)
        val hasBall = ballPhysics.state.ownerId == agent.id
        var moved = PlayerMovementSystem.moveAgentToward(
            agent = agent.copy(isUserControlled = true),
            desiredDirection = dir,
            sprint = input.sprint,
            hasBall = hasBall,
            dt = dt
        )

        val aimDir = if (dir.horizontalLength() > 0.15f) {
            dir.horizontalNormalized()
        } else {
            Vec3.fromYaw(moved.facingYaw)
        }

        if (hasBall) {
            when {
                input.shootQueued -> {
                    val goalDir = (Vec3(PitchConstants.HALF_LENGTH, 0f, 0f) - moved.position).horizontalNormalized()
                    val shotDir = if (dir.horizontalLength() > 0.25f) {
                        Vec3.lerp(goalDir, aimDir, 0.55f).horizontalNormalized()
                    } else goalDir
                    ballPhysics.kickShot(moved.id, true, shotDir, input.shootCharge, input.curveSwipe)
                    soundEngine?.playKick(input.shootCharge)
                    state = state.copy(
                        stats = state.stats.copy(homeShots = state.stats.homeShots + 1),
                        commentaryText = "${moved.data.name} unleashes a shot!"
                    )
                    moved = moved.copy(
                        actionState = PlayerActionState.SHOOT,
                        actionTimerSec = 0.28f,
                        pickupCooldownSec = 0.35f
                    )
                }

                input.crossQueued -> {
                    val target = findDirectionalTeammate(moved, aimDir)
                    val passDir = target?.let { (it.position - moved.position).horizontalNormalized() } ?: aimDir
                    rulesEngine.onPassPlayed(moved, ballPhysics.state.position, players, state.restartType)
                    ballPhysics.kickPass(moved.id, true, passDir, input.crossCharge, lofted = true)
                    soundEngine?.playKick(input.crossCharge)
                    state = state.copy(stats = state.stats.copy(homePasses = state.stats.homePasses + 1))
                    moved = moved.copy(
                        actionState = PlayerActionState.PASS,
                        actionTimerSec = 0.25f,
                        pickupCooldownSec = 0.32f
                    )
                }

                input.passQueued -> {
                    val target = findDirectionalTeammate(moved, aimDir)
                    val passDir = target?.let { (it.position + it.velocity * 0.22f - moved.position).horizontalNormalized() } ?: aimDir
                    val power = target?.let { (moved.position.horizontalDistanceTo(it.position) / 30f).coerceIn(0.32f, 0.9f) }
                        ?: input.passCharge
                    rulesEngine.onPassPlayed(moved, ballPhysics.state.position, players, state.restartType)
                    ballPhysics.kickPass(moved.id, true, passDir, power, lofted = false)
                    soundEngine?.playKick(power)
                    state = state.copy(stats = state.stats.copy(homePasses = state.stats.homePasses + 1))
                    moved = moved.copy(
                        actionState = PlayerActionState.PASS,
                        actionTimerSec = 0.22f,
                        pickupCooldownSec = 0.32f
                    )
                }
            }
        } else {
            // Defending context controls: Cross button = Slide Tackle, Shoot button = Stand Tackle / Press
            if (input.crossQueued && moved.tackleCooldownSec <= 0f) {
                moved = attemptTackle(moved, slide = true)
            } else if (input.shootQueued && moved.tackleCooldownSec <= 0f) {
                moved = attemptTackle(moved, slide = false)
            }
        }

        return moved
    }

    private fun stepAIPlayer(agent: PlayerAgent, tacticalCtx: FrameTacticalContext, dt: Float): PlayerAgent {
        val formation = if (agent.isHome) homeTeam.formation else awayTeam.formation
        val decision = footballAI.decideWithContext(agent, tacticalCtx, ballPhysics.state, formation, difficulty, dt)
        val hasBall = ballPhysics.state.ownerId == agent.id

        var moved = PlayerMovementSystem.moveAgentToward(
            agent = agent.copy(isUserControlled = false, aiState = decision.aiState),
            desiredDirection = decision.moveDirection,
            sprint = decision.sprint,
            hasBall = hasBall,
            dt = dt
        )

        when (val act = decision.action) {
            is AIAction.Pass -> if (hasBall) {
                val passDir = (act.targetPos - moved.position).horizontalNormalized()
                rulesEngine.onPassPlayed(moved, ballPhysics.state.position, players, state.restartType)
                ballPhysics.kickPass(moved.id, moved.isHome, passDir, act.power, act.lofted)
                soundEngine?.playKick(act.power)
                state = state.copy(
                    stats = if (moved.isHome) state.stats.copy(homePasses = state.stats.homePasses + 1)
                    else state.stats.copy(awayPasses = state.stats.awayPasses + 1)
                )
                moved = moved.copy(
                    actionState = PlayerActionState.PASS,
                    actionTimerSec = 0.22f,
                    pickupCooldownSec = 0.35f
                )
            }

            is AIAction.Shoot -> if (hasBall) {
                val shotDir = (act.targetPos - moved.position).horizontalNormalized()
                ballPhysics.kickShot(moved.id, moved.isHome, shotDir, act.power, act.curve)
                soundEngine?.playKick(act.power)
                state = state.copy(
                    stats = if (moved.isHome) state.stats.copy(homeShots = state.stats.homeShots + 1)
                    else state.stats.copy(awayShots = state.stats.awayShots + 1),
                    commentaryText = "${moved.data.name} strikes on goal!"
                )
                moved = moved.copy(
                    actionState = PlayerActionState.SHOOT,
                    actionTimerSec = 0.28f,
                    pickupCooldownSec = 0.35f
                )
            }

            is AIAction.Tackle -> if (!hasBall && moved.tackleCooldownSec <= 0f) {
                moved = attemptTackle(moved, slide = act.slide)
            }

            is AIAction.GKDive -> {
                moved = moved.copy(
                    actionState = PlayerActionState.GK_DIVE,
                    velocity = act.diveVelocity,
                    diveDir = act.diveVelocity.horizontalNormalized(),
                    actionTimerSec = 0.55f
                )
            }

            AIAction.NONE -> {}
        }

        return moved
    }

    private fun attemptTackle(tackler: PlayerAgent, slide: Boolean): PlayerAgent {
        val lungeDir = (ballPhysics.state.position - tackler.position).horizontalNormalized()
        val lungeSpeed = if (slide) 11.5f else 7.2f
        val distToBall = tackler.position.horizontalDistanceTo(ballPhysics.state.position)
        val carrier = players.firstOrNull { it.id == ballPhysics.state.ownerId && it.isHome != tackler.isHome }

        if (distToBall < (if (slide) 2.5f else 1.75f)) {
            val winChance = (0.55f + (tackler.data.attributes.tackling / 100f) * 0.35f)
            val wonClean = random.nextFloat() < winChance
            if (wonClean) {
                ballPhysics.clearOwner()
                ballPhysics.applyKick(
                    kickerId = tackler.id,
                    isHome = tackler.isHome,
                    targetVelocity = lungeDir * 7.5f
                )
                soundEngine?.playKick(0.4f)
                state = state.copy(
                    stats = if (tackler.isHome) state.stats.copy(homeTackles = state.stats.homeTackles + 1)
                    else state.stats.copy(awayTackles = state.stats.awayTackles + 1),
                    commentaryText = "Clean tackle by ${tackler.data.name}!"
                )
            } else if (carrier != null) {
                val foul = rulesEngine.evaluateTackleFoul(tackler, carrier, slide, false, random.nextFloat())
                if (foul is RuleOutcome.FoulCalled) {
                    handleFoul(foul)
                }
            }
        }

        return tackler.copy(
            velocity = lungeDir * lungeSpeed,
            facingYaw = lungeDir.yawRadians(),
            actionState = if (slide) PlayerActionState.SLIDE_TACKLE else PlayerActionState.STAND_TACKLE,
            actionTimerSec = if (slide) 0.48f else 0.22f,
            tackleCooldownSec = if (slide) 1.35f else 0.75f
        )
    }

    private fun attemptBallPickupOrInterception() {
        val bPos = ballPhysics.state.position
        val bSpeed = ballPhysics.state.velocity.length()

        var bestCandidate: PlayerAgent? = null
        var bestDist = Float.MAX_VALUE

        for (agent in players) {
            if (agent.sentOff || agent.pickupCooldownSec > 0f) continue
            val reachY = if (agent.assignedPosition == PlayerPosition.GK) 2.35f else 1.55f
            if (bPos.y > reachY) continue

            val reachXZ = when {
                agent.assignedPosition == PlayerPosition.GK && agent.actionState == PlayerActionState.GK_DIVE -> 1.85f
                agent.assignedPosition == PlayerPosition.GK -> 1.35f
                else -> 1.05f
            }

            val d = agent.position.horizontalDistanceTo(bPos)
            if (d <= reachXZ && d < bestDist) {
                bestDist = d
                bestCandidate = agent
            }
        }

        val catcher = bestCandidate ?: return

        // Check offside if a teammate just passed the ball
        if (ballPhysics.state.lastPassIsEligibleForOffside &&
            ballPhysics.state.lastPasserId != catcher.id
        ) {
            val offsideOutcome = rulesEngine.checkPlayerInvolvementForOffside(catcher)
            if (offsideOutcome is RuleOutcome.OffsideCalled) {
                handleOffside(offsideOutcome)
                return
            }
        }

        // Goalkeeper save check on fast shots
        if (catcher.assignedPosition == PlayerPosition.GK &&
            bSpeed > 15f &&
            ballPhysics.state.lastTouchIsHome != catcher.isHome
        ) {
            soundEngine?.playNetSwish()
            state = rulesEngine.appendEvent(
                state,
                MatchEvent(state.matchMinute, MatchEventType.SAVE, catcher.isHome, catcher.data.name, "Great stop")
            ).copy(
                stats = if (catcher.isHome) state.stats.copy(awayShotsOnTarget = state.stats.awayShotsOnTarget + 1)
                else state.stats.copy(homeShotsOnTarget = state.stats.homeShotsOnTarget + 1),
                commentaryText = "Brilliant save by ${catcher.data.name}!"
            )
            // High shot power may parry rather than catch cleanly
            if (bSpeed > 25f && random.nextFloat() < 0.45f) {
                val parryDir = Vec3(if (catcher.isHome) 1f else -1f, 0.25f, if (random.nextBoolean()) 0.7f else -0.7f)
                ballPhysics.applyKick(catcher.id, catcher.isHome, parryDir.normalized() * 11f)
                return
            }
        }

        ballPhysics.attachToOwner(catcher.id, catcher.isHome, bPos, catcher.velocity)
        if (catcher.isHome && catcher.assignedPosition != PlayerPosition.GK) {
            controlledHomePlayerId = catcher.id
        }
    }

    private fun handleGoal(scoringIsHome: Boolean, scorerName: String) {
        soundEngine?.playWhistle(longBlast = false)
        soundEngine?.playGoalRoar()
        celebrationTimerSec = 2.6f

        val nextHome = state.homeScore + if (scoringIsHome) 1 else 0
        val nextAway = state.awayScore + if (!scoringIsHome) 1 else 0
        val st = state.stats
        val nextStats = if (scoringIsHome) {
            st.copy(homeShotsOnTarget = st.homeShotsOnTarget + 1)
        } else {
            st.copy(awayShotsOnTarget = st.awayShotsOnTarget + 1)
        }

        state = rulesEngine.appendEvent(
            state,
            MatchEvent(state.matchMinute, MatchEventType.GOAL, scoringIsHome, scorerName, "$nextHome - $nextAway")
        ).copy(
            homeScore = nextHome,
            awayScore = nextAway,
            stats = nextStats,
            bannerText = "GOAL! $scorerName",
            bannerTimerSec = 2.6f,
            commentaryText = "GOAL! $scorerName scores for ${if (scoringIsHome) homeTeam.identity.clubName else awayTeam.identity.clubName}!"
        )

        players = players.map { p ->
            if (p.isHome == scoringIsHome && !p.sentOff) {
                p.copy(actionState = PlayerActionState.CELEBRATE)
            } else p
        }
    }

    private fun handleOffside(outcome: RuleOutcome.OffsideCalled) {
        soundEngine?.playWhistle(longBlast = false)
        restartHoldTimerSec = 1.4f
        val st = state.stats
        val nextStats = if (outcome.offendingIsHome) {
            st.copy(homeOffsides = st.homeOffsides + 1)
        } else {
            st.copy(awayOffsides = st.awayOffsides + 1)
        }
        state = rulesEngine.appendEvent(
            state,
            MatchEvent(state.matchMinute, MatchEventType.OFFSIDE, outcome.offendingIsHome, outcome.playerName)
        ).copy(
            restartType = RestartType.INDIRECT_FREE_KICK,
            restartIsHome = !outcome.offendingIsHome,
            restartPosition = outcome.position,
            stats = nextStats,
            offsideLine = outcome.line,
            bannerText = "OFFSIDE",
            bannerTimerSec = 1.6f,
            commentaryText = "Flag is up — ${outcome.playerName} caught offside!"
        )
        ballPhysics.reset(outcome.position)
        positionPlayersForRestart(RestartType.INDIRECT_FREE_KICK, !outcome.offendingIsHome, outcome.position)
    }

    private fun handleFoul(foul: RuleOutcome.FoulCalled) {
        soundEngine?.playWhistle(longBlast = false)
        restartHoldTimerSec = 1.3f

        var updatedPlayers = players.map { p ->
            if (p.id == foul.offenderId) {
                val newYellows = p.yellowCards + if (foul.yellowCard) 1 else 0
                val isRed = foul.redCard || newYellows >= 2
                p.copy(yellowCards = newYellows, sentOff = isRed)
            } else p
        }
        players = updatedPlayers

        var nextState = rulesEngine.appendEvent(
            state,
            MatchEvent(
                minute = state.matchMinute,
                type = when {
                    foul.redCard -> MatchEventType.RED_CARD
                    foul.yellowCard -> MatchEventType.YELLOW_CARD
                    else -> MatchEventType.FOUL
                },
                isHomeTeam = foul.foulingIsHome,
                playerName = foul.offenderName
            )
        )

        val label = when {
            foul.redCard -> "RED CARD!"
            foul.yellowCard -> "YELLOW CARD"
            foul.restartType == RestartType.PENALTY_KICK -> "PENALTY!"
            else -> "FREE KICK"
        }

        nextState = nextState.copy(
            restartType = foul.restartType,
            restartIsHome = !foul.foulingIsHome,
            restartPosition = foul.position,
            bannerText = label,
            bannerTimerSec = 1.7f,
            commentaryText = "$label against ${foul.offenderName}!"
        )
        state = nextState
        ballPhysics.reset(foul.position)
        positionPlayersForRestart(foul.restartType, !foul.foulingIsHome, foul.position)
    }

    private fun handleRestart(type: RestartType, isHome: Boolean, pos: Vec3) {
        soundEngine?.playWhistle(longBlast = false)
        restartHoldTimerSec = 0.85f
        val st = state.stats
        val nextStats = if (type == RestartType.CORNER_KICK) {
            if (isHome) st.copy(homeCorners = st.homeCorners + 1)
            else st.copy(awayCorners = st.awayCorners + 1)
        } else st

        val banner = when (type) {
            RestartType.THROW_IN -> "THROW-IN"
            RestartType.CORNER_KICK -> "CORNER KICK"
            RestartType.GOAL_KICK -> "GOAL KICK"
            else -> ""
        }
        state = state.copy(
            restartType = type,
            restartIsHome = isHome,
            restartPosition = pos,
            stats = nextStats,
            bannerText = banner,
            bannerTimerSec = 1.2f,
            offsideLine = OffsideReplayLine(0f, 0f, false)
        )
        ballPhysics.reset(pos)
        positionPlayersForRestart(type, isHome, pos)
    }

    private fun executeRestartPlay() {
        val type = state.restartType
        val isHome = state.restartIsHome
        val pos = state.restartPosition
        val taker = players
            .filter { it.isHome == isHome && !it.sentOff }
            .minByOrNull { it.position.horizontalDistanceTo(pos) }

        if (taker != null) {
            when (type) {
                RestartType.KICK_OFF -> {
                    val mate = players.firstOrNull {
                        it.isHome == isHome && it.id != taker.id && it.assignedPosition != PlayerPosition.GK
                    }
                    val dir = mate?.let { (it.position - pos).horizontalNormalized() }
                        ?: Vec3(if (isHome) -1f else 1f, 0f, 0.3f)
                    ballPhysics.kickPass(taker.id, isHome, dir, 0.38f, lofted = false, eligibleForOffside = false)
                }
                RestartType.PENALTY_KICK -> {
                    val targetX = if (isHome) PitchConstants.HALF_LENGTH else -PitchConstants.HALF_LENGTH
                    val aimZ = (random.nextFloat() * 2f - 1f) * (PitchConstants.GOAL_HALF_WIDTH - 0.5f)
                    val dir = (Vec3(targetX, 0f, aimZ) - pos).horizontalNormalized()
                    ballPhysics.kickShot(taker.id, isHome, dir, 0.85f, 0.25f)
                    soundEngine?.playKick(0.85f)
                }
                RestartType.CORNER_KICK -> {
                    val boxTarget = Vec3(
                        if (isHome) PitchConstants.HALF_LENGTH - 9f else -PitchConstants.HALF_LENGTH + 9f,
                        0f,
                        0f
                    )
                    ballPhysics.kickPass(taker.id, isHome, (boxTarget - pos).horizontalNormalized(), 0.72f, lofted = true, eligibleForOffside = false)
                    soundEngine?.playKick(0.72f)
                }
                else -> {
                    val forward = Vec3(if (isHome) 1f else -1f, 0f, -pos.z * 0.03f).horizontalNormalized()
                    ballPhysics.kickPass(taker.id, isHome, forward, 0.55f, lofted = type == RestartType.GOAL_KICK, eligibleForOffside = false)
                    soundEngine?.playKick(0.55f)
                }
            }
        }
        state = state.copy(restartType = RestartType.NONE, offsideLine = OffsideReplayLine(0f, 0f, false))
    }

    private fun positionPlayersForRestart(type: RestartType, restartIsHome: Boolean, spot: Vec3) {
        players = players.map { agent ->
            if (agent.sentOff) return@map agent
            val formation = if (agent.isHome) homeTeam.formation else awayTeam.formation
            var target = footballAI.computeAnchorPosition(
                formation = formation,
                slotIndex = agent.slotIndex,
                isHome = agent.isHome,
                ballPos = spot,
                teamInPossession = agent.isHome == restartIsHome
            )
            if (type == RestartType.KICK_OFF) {
                val ownHalfClamp = if (agent.isHome) minOf(target.x, -1.5f) else maxOf(target.x, 1.5f)
                target = target.copy(x = ownHalfClamp)
            }
            agent.copy(
                position = target,
                velocity = Vec3.ZERO,
                actionState = PlayerActionState.IDLE,
                actionTimerSec = 0f
            )
        }

        // Place restart taker near the ball
        val taker = players
            .filter { it.isHome == restartIsHome && !it.sentOff && (type == RestartType.GOAL_KICK || it.assignedPosition != PlayerPosition.GK) }
            .minByOrNull { it.position.horizontalDistanceTo(spot) }
        if (taker != null) {
            players = players.map { p ->
                if (p.id == taker.id) {
                    p.copy(position = spot + Vec3(if (restartIsHome) -0.9f else 0.9f, 0f, 0f))
                } else p
            }
            if (restartIsHome && taker.assignedPosition != PlayerPosition.GK) {
                controlledHomePlayerId = taker.id
            }
        }
    }

    private fun findDirectionalTeammate(carrier: PlayerAgent, aimDir: Vec3): PlayerAgent? {
        return players
            .filter { it.isHome == carrier.isHome && it.id != carrier.id && !it.sentOff }
            .maxByOrNull { mate ->
                val toMate = (mate.position - carrier.position).flat()
                val dist = toMate.horizontalLength().coerceAtLeast(0.5f)
                if (dist > 45f) -999f
                else {
                    val alignment = toMate.horizontalNormalized().dot(aimDir)
                    alignment * 14f - dist * 0.25f
                }
            }
    }

    private fun switchToBestDefender() {
        val next = players
            .filter { it.isHome && !it.sentOff && it.assignedPosition != PlayerPosition.GK && it.id != controlledHomePlayerId }
            .minByOrNull { it.position.horizontalDistanceTo(ballPhysics.state.position) }
        if (next != null) {
            controlledHomePlayerId = next.id
        }
    }
}
