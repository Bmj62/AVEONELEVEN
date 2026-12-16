package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.career.CareerRepository
import com.example.career.CareerTransactionResult
import com.example.career.SquadGenerator
import com.example.core.PhysicsConstants
import com.example.core.PitchConstants
import com.example.core.SoundEngine
import com.example.match.MatchEngine
import com.example.match.PlayerAgent
import com.example.match.UserMatchInput
import com.example.model.CareerSave
import com.example.model.ClubIdentity
import com.example.model.Division
import com.example.model.Formation
import com.example.model.GameSettings
import com.example.model.MatchPhase
import com.example.model.MatchRewardResult
import com.example.model.MatchState
import com.example.model.MatchStats
import com.example.model.StadiumSection
import com.example.model.TeamData
import com.example.model.TransferListing
import com.example.renderer.RenderSceneSnapshot
import com.example.save.MatchHistoryDatabase
import com.example.save.MatchHistoryRepository
import com.example.save.MatchRecordEntity
import com.example.save.SaveLoadResult
import com.example.save.SaveManager
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed class AppRoute {
    data object MainMenu : AppRoute()
    data object ClubCreation : AppRoute()
    data object CareerDashboard : AppRoute()
    data object SquadManagement : AppRoute()
    data object TransferMarket : AppRoute()
    data object LeagueCup : AppRoute()
    data object StadiumUpgrade : AppRoute()
    data object Match : AppRoute()
    data object Settings : AppRoute()
}

data class ActiveMatchContext(
    val matchId: String,
    val isCareerFixture: Boolean,
    val isCupMatch: Boolean,
    val homeTeam: TeamData,
    val awayTeam: TeamData
)

/**
 * Throttled HUD-only projection of MatchState (excludes 60Hz timers like halfElapsedSec)
 * so Jetpack Compose does not recompose the full MatchScreen 60 times per second.
 */
data class MatchHudUiState(
    val phase: MatchPhase = MatchPhase.PRE_KICKOFF,
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val penaltyHomeScore: Int = 0,
    val penaltyAwayScore: Int = 0,
    val penaltyRound: Int = 0,
    val matchMinute: Int = 0,
    val bannerText: String = "KICK-OFF",
    val bannerVisible: Boolean = true,
    val commentaryText: String = "Welcome to Aveon Arena!",
    val stats: MatchStats = MatchStats()
)

data class RadarDot(
    val nx: Float,
    val nz: Float,
    val kind: Int // 0 = controlled, 1 = home, 2 = away
)

/**
 * Compact, ~12Hz throttled radar & player-control HUD state.
 * Also updates immediately whenever ball ownership toggles so action labels stay responsive.
 */
data class MatchRadarUiState(
    val dots: List<RadarDot> = emptyList(),
    val ballNx: Float = 0.5f,
    val ballNz: Float = 0.5f,
    val controlledPlayerName: String = "",
    val controlledPlayerStamina: Float = 100f,
    val controlledHasBall: Boolean = false
)

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val saveManager = SaveManager(File(application.filesDir, "saves"))
    private val historyRepo = MatchHistoryRepository(
        MatchHistoryDatabase.getInstance(application).matchHistoryDao()
    )
    private val ioMutex = Mutex()
    val soundEngine = SoundEngine()

    private val _route = MutableStateFlow<AppRoute>(AppRoute.MainMenu)
    val route: StateFlow<AppRoute> = _route.asStateFlow()

    private val _careerSave = MutableStateFlow<CareerSave?>(null)
    val careerSave: StateFlow<CareerSave?> = _careerSave.asStateFlow()

    private val _settings = MutableStateFlow(GameSettings())
    val settings: StateFlow<GameSettings> = _settings.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _matchHud = MutableStateFlow(MatchHudUiState())
    val matchHud: StateFlow<MatchHudUiState> = _matchHud.asStateFlow()

    private val _matchRadar = MutableStateFlow(MatchRadarUiState())
    val matchRadar: StateFlow<MatchRadarUiState> = _matchRadar.asStateFlow()

    private val _matchReward = MutableStateFlow<MatchRewardResult?>(null)
    val matchReward: StateFlow<MatchRewardResult?> = _matchReward.asStateFlow()

    private val _isMatchPaused = MutableStateFlow(false)
    val isMatchPaused: StateFlow<Boolean> = _isMatchPaused.asStateFlow()

    val recentMatches: StateFlow<List<MatchRecordEntity>> = historyRepo.recentMatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @Volatile
    private var activeEngine: MatchEngine? = null
    @Volatile
    private var activeContext: ActiveMatchContext? = null
    @Volatile
    private var currentTouchInput = UserMatchInput()
    @Volatile
    private var hasUserMutatedCareer = false
    @Volatile
    private var hasUserMutatedSettings = false
    private val queuedOneShotLock = Any()
    private var lastRadarEmitNs = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            ioMutex.withLock {
                if (!hasUserMutatedSettings) {
                    val loadedSettings = saveManager.loadSettings()
                    _settings.value = loadedSettings
                    soundEngine.soundEnabled = loadedSettings.soundEnabled
                }
                if (!hasUserMutatedCareer) {
                    when (val res = saveManager.loadCareer()) {
                        is SaveLoadResult.Success -> {
                            _careerSave.value = res.save
                            if (res.recoveredFromBackup) {
                                _statusMessage.value = "Recovered career save from backup."
                            }
                        }
                        is SaveLoadResult.Corrupted -> {
                            _statusMessage.value = "Previous save was corrupted; ready for a fresh career."
                        }
                        SaveLoadResult.NotFound -> {}
                    }
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun navigateTo(dest: AppRoute) {
        soundEngine.playUiClick()
        _route.value = dest
    }

    fun createCareer(identity: ClubIdentity, stadiumName: String) {
        hasUserMutatedCareer = true
        val newCareer = CareerRepository.createNewCareer(identity, stadiumName)
        _careerSave.value = newCareer
        viewModelScope.launch(Dispatchers.IO) {
            ioMutex.withLock { saveManager.saveCareer(newCareer) }
        }
        soundEngine.playUiClick()
        _route.value = AppRoute.CareerDashboard
    }

    fun updateSettings(updated: GameSettings) {
        hasUserMutatedSettings = true
        _settings.value = updated
        soundEngine.soundEnabled = updated.soundEnabled
        viewModelScope.launch(Dispatchers.IO) {
            ioMutex.withLock { saveManager.saveSettings(updated) }
        }
    }

    fun setFormation(formation: Formation) {
        val cur = _careerSave.value ?: return
        val next = CareerRepository.setFormation(cur, formation)
        persistCareer(next)
    }

    fun swapPlayers(playerIdA: String, playerIdB: String) {
        val cur = _careerSave.value ?: return
        val next = CareerRepository.swapPlayers(cur, playerIdA, playerIdB)
        persistCareer(next)
    }

    fun trainPlayer(playerId: String) {
        val cur = _careerSave.value ?: return
        when (val res = CareerRepository.trainPlayer(cur, playerId)) {
            is CareerTransactionResult.Success -> {
                persistCareer(res.updatedSave)
                _statusMessage.value = res.message
            }
            is CareerTransactionResult.Failure -> _statusMessage.value = res.reason
        }
    }

    fun recoverFitness(fullTeamBoost: Boolean) {
        val cur = _careerSave.value ?: return
        when (val res = CareerRepository.recoverSquadFitness(cur, fullTeamBoost)) {
            is CareerTransactionResult.Success -> {
                persistCareer(res.updatedSave)
                _statusMessage.value = res.message
            }
            is CareerTransactionResult.Failure -> _statusMessage.value = res.reason
        }
    }

    fun buyPlayer(listing: TransferListing) {
        val cur = _careerSave.value ?: return
        when (val res = CareerRepository.buyPlayer(cur, listing)) {
            is CareerTransactionResult.Success -> {
                persistCareer(res.updatedSave)
                _statusMessage.value = res.message
            }
            is CareerTransactionResult.Failure -> _statusMessage.value = res.reason
        }
    }

    fun sellPlayer(playerId: String) {
        val cur = _careerSave.value ?: return
        when (val res = CareerRepository.sellPlayer(cur, playerId)) {
            is CareerTransactionResult.Success -> {
                persistCareer(res.updatedSave)
                _statusMessage.value = res.message
            }
            is CareerTransactionResult.Failure -> _statusMessage.value = res.reason
        }
    }

    fun upgradeStadium(section: StadiumSection) {
        val cur = _careerSave.value ?: return
        when (val res = CareerRepository.upgradeStadiumSection(cur, section)) {
            is CareerTransactionResult.Success -> {
                persistCareer(res.updatedSave)
                _statusMessage.value = res.message
            }
            is CareerTransactionResult.Failure -> _statusMessage.value = res.reason
        }
    }

    fun startQuickExhibitionMatch() {
        val home = _careerSave.value?.playerClub ?: run {
            val squad = SquadGenerator.generateStartingSquad(777L)
            TeamData(
                id = "quick_home",
                identity = ClubIdentity("Aveon United", "AVE"),
                squad = squad,
                startingIds = squad.take(11).map { it.id },
                benchIds = squad.drop(11).map { it.id }
            )
        }
        val away = SquadGenerator.generateOpponentClubs(Division.AMATEUR, System.currentTimeMillis()).first()
        launchMatch(
            ActiveMatchContext(
                matchId = UUID.randomUUID().toString(),
                isCareerFixture = false,
                isCupMatch = false,
                homeTeam = home,
                awayTeam = away
            )
        )
    }

    fun startNextCareerLeagueMatch() {
        val save = _careerSave.value ?: return
        val md = save.league.currentMatchday
        val fixture = save.league.fixtures.firstOrNull {
            it.matchday == md && !it.isPlayed &&
                (it.homeTeamId == save.playerClub.id || it.awayTeamId == save.playerClub.id)
        } ?: return

        val oppId = if (fixture.homeTeamId == save.playerClub.id) fixture.awayTeamId else fixture.homeTeamId
        val opp = save.league.opponents.firstOrNull { it.id == oppId } ?: save.league.opponents.first()
        launchMatch(
            ActiveMatchContext(
                matchId = fixture.id,
                isCareerFixture = true,
                isCupMatch = false,
                homeTeam = save.playerClub,
                awayTeam = opp
            )
        )
    }

    fun startNextCupMatch() {
        val save = _careerSave.value ?: return
        if (save.tournament.isEliminated || save.tournament.isCompleted) return
        val stage = save.tournament.currentStage
        val match = save.tournament.matches.firstOrNull {
            it.stage == stage && it.winnerTeamId == null &&
                (it.homeTeamId == save.playerClub.id || it.awayTeamId == save.playerClub.id)
        } ?: return
        val oppId = if (match.homeTeamId == save.playerClub.id) match.awayTeamId else match.homeTeamId
        val opp = save.league.opponents.firstOrNull { it.id == oppId } ?: save.league.opponents.first()
        launchMatch(
            ActiveMatchContext(
                matchId = match.id,
                isCareerFixture = true,
                isCupMatch = true,
                homeTeam = save.playerClub,
                awayTeam = opp
            )
        )
    }

    private fun launchMatch(ctx: ActiveMatchContext) {
        val cfg = _settings.value
        val engine = MatchEngine(
            homeTeam = ctx.homeTeam,
            awayTeam = ctx.awayTeam,
            difficulty = cfg.difficulty,
            halfDurationSec = (cfg.matchHalfMinutes * 45).toFloat(),
            isCareerFixture = ctx.isCareerFixture,
            isCupMatch = ctx.isCupMatch,
            allowExtraTimeAndPenalties = ctx.isCupMatch,
            soundEngine = soundEngine
        )
        activeContext = ctx
        activeEngine = engine
        lastRadarEmitNs = 0L
        _matchReward.value = null
        _isMatchPaused.value = false
        _matchHud.value = projectHudState(engine.state, includeStats = true)
        _matchRadar.value = projectRadarState(engine)
        _route.value = AppRoute.Match
    }

    fun updateContinuousControls(moveX: Float, moveZ: Float, sprint: Boolean) {
        synchronized(queuedOneShotLock) {
            currentTouchInput = currentTouchInput.copy(
                moveX = moveX,
                moveZ = moveZ,
                sprint = sprint
            )
        }
    }

    fun triggerPassOrSwitch(charge: Float) {
        val engine = activeEngine ?: return
        val owner = engine.ballPhysics.state.ownerId
        val controlledHasBall = owner != null && owner == engine.controlledHomePlayerId
        synchronized(queuedOneShotLock) {
            currentTouchInput = if (controlledHasBall) {
                currentTouchInput.copy(passQueued = true, passCharge = charge)
            } else {
                currentTouchInput.copy(switchQueued = true)
            }
        }
    }

    fun triggerCrossOrSlide(charge: Float) {
        synchronized(queuedOneShotLock) {
            currentTouchInput = currentTouchInput.copy(crossQueued = true, crossCharge = charge)
        }
    }

    fun triggerShootOrTackle(charge: Float, curveSwipe: Float = 0f) {
        synchronized(queuedOneShotLock) {
            currentTouchInput = currentTouchInput.copy(
                shootQueued = true,
                shootCharge = charge,
                curveSwipe = curveSwipe
            )
        }
    }

    fun onMatchSimulationTick(dt: Float) {
        val engine = activeEngine ?: return
        if (_isMatchPaused.value) return

        val inputToConsume: UserMatchInput
        synchronized(queuedOneShotLock) {
            inputToConsume = currentTouchInput
            currentTouchInput = currentTouchInput.copy(
                passQueued = false,
                crossQueued = false,
                shootQueued = false,
                switchQueued = false,
                curveSwipe = 0f
            )
        }

        // Fixed sub-stepping for deterministic ball physics
        var remaining = dt.coerceAtMost(0.05f)
        while (remaining > 0.0001f) {
            val stepDt = minOf(remaining, PhysicsConstants.FIXED_DT)
            engine.step(stepDt, inputToConsume)
            remaining -= stepDt
        }

        val nextState = engine.state
        val includeStats = nextState.phase == MatchPhase.HALF_TIME ||
            nextState.phase == MatchPhase.PENALTY_SHOOTOUT ||
            nextState.phase == MatchPhase.FULL_TIME
        val nextHud = projectHudState(nextState, includeStats = includeStats)
        if (nextHud != _matchHud.value) {
            _matchHud.value = nextHud
            if (nextState.phase == MatchPhase.FULL_TIME && _matchReward.value == null) {
                finalizeMatchResults(nextState)
            }
        }

        // Throttle radar & stamina UI projection (~12 Hz) or immediate emit on possession change
        val nowNs = System.nanoTime()
        val controlledId = engine.controlledHomePlayerId
        val controlledHasBall = controlledId != null && engine.ballPhysics.state.ownerId == controlledId
        if (nowNs - lastRadarEmitNs >= 80_000_000L || controlledHasBall != _matchRadar.value.controlledHasBall) {
            lastRadarEmitNs = nowNs
            _matchRadar.value = projectRadarState(engine)
        }
    }

    fun resumeSecondHalf() {
        activeEngine?.resumeSecondHalf()
        activeEngine?.let {
            _matchHud.value = projectHudState(it.state, includeStats = true)
            _matchRadar.value = projectRadarState(it)
        }
    }

    fun takePenaltyKick(directionIndex: Int) {
        activeEngine?.executePenaltyShootoutRound(directionIndex)
        activeEngine?.let {
            _matchHud.value = projectHudState(it.state, includeStats = true)
            if (it.state.phase == MatchPhase.FULL_TIME && _matchReward.value == null) {
                finalizeMatchResults(it.state)
            }
        }
    }

    fun substituteInMatch(outPlayerId: String, inPlayerId: String) {
        val ctx = activeContext ?: return
        val inPlayer = ctx.homeTeam.squad.firstOrNull { it.id == inPlayerId } ?: return
        if (activeEngine?.substituteHomePlayer(outPlayerId, inPlayer) == true) {
            activeEngine?.let {
                _matchHud.value = projectHudState(it.state, includeStats = true)
                _matchRadar.value = projectRadarState(it)
            }
        }
    }

    fun togglePauseMatch(paused: Boolean) {
        if (paused) {
            activeEngine?.let {
                _matchHud.value = projectHudState(it.state, includeStats = true)
            }
        }
        _isMatchPaused.value = paused
    }

    fun getActivePlayersForMatch(): List<PlayerAgent> =
        activeEngine?.players ?: emptyList()

    fun getRenderSnapshot(): RenderSceneSnapshot {
        val engine = activeEngine
        val ctx = activeContext
        val cfg = _settings.value
        val curCareer = _careerSave.value
        if (engine == null || ctx == null) {
            return RenderSceneSnapshot(
                stadium = curCareer?.stadium ?: com.example.model.StadiumData(),
                graphicsPreset = cfg.graphicsPreset,
                stadiumPreviewMode = true
            )
        }
        return RenderSceneSnapshot(
            ball = engine.ballPhysics.state,
            players = engine.players,
            controlledPlayerId = engine.controlledHomePlayerId,
            homeKit = ctx.homeTeam.identity.homeKit,
            awayKit = ctx.awayTeam.identity.awayKit,
            stadium = curCareer?.stadium ?: com.example.model.StadiumData(),
            graphicsPreset = cfg.graphicsPreset,
            offsideLine = engine.state.offsideLine,
            showOffsideLine = cfg.showOffsideLine,
            celebrationActive = engine.state.bannerText.startsWith("GOAL"),
            stadiumPreviewMode = false
        )
    }

    private fun projectHudState(state: MatchState, includeStats: Boolean): MatchHudUiState =
        MatchHudUiState(
            phase = state.phase,
            homeScore = state.homeScore,
            awayScore = state.awayScore,
            penaltyHomeScore = state.penaltyHomeScore,
            penaltyAwayScore = state.penaltyAwayScore,
            penaltyRound = state.penaltyRound,
            matchMinute = state.matchMinute,
            bannerText = state.bannerText,
            bannerVisible = state.bannerTimerSec > 0f && state.bannerText.isNotEmpty(),
            commentaryText = state.commentaryText,
            stats = if (includeStats) state.stats else _matchHud.value.stats
        )

    private fun projectRadarState(engine: MatchEngine): MatchRadarUiState {
        val players = engine.players
        val controlledId = engine.controlledHomePlayerId
        val dots = ArrayList<RadarDot>(players.size)
        var controlledName = ""
        var controlledStamina = 100f
        val invLen = 1f / (PitchConstants.HALF_LENGTH * 2f)
        val invWid = 1f / (PitchConstants.HALF_WIDTH * 2f)

        for (i in players.indices) {
            val p = players[i]
            if (p.sentOff) continue
            val nx = ((p.position.x + PitchConstants.HALF_LENGTH) * invLen).coerceIn(0f, 1f)
            val nz = ((p.position.z + PitchConstants.HALF_WIDTH) * invWid).coerceIn(0f, 1f)
            val isCtrl = p.id == controlledId
            if (isCtrl) {
                controlledName = p.data.name
                controlledStamina = p.stamina
            }
            dots.add(RadarDot(nx, nz, if (isCtrl) 0 else if (p.isHome) 1 else 2))
        }

        val bp = engine.ballPhysics.state.position
        return MatchRadarUiState(
            dots = dots,
            ballNx = ((bp.x + PitchConstants.HALF_LENGTH) * invLen).coerceIn(0f, 1f),
            ballNz = ((bp.z + PitchConstants.HALF_WIDTH) * invWid).coerceIn(0f, 1f),
            controlledPlayerName = controlledName,
            controlledPlayerStamina = controlledStamina,
            controlledHasBall = controlledId != null && engine.ballPhysics.state.ownerId == controlledId
        )
    }

    private fun finalizeMatchResults(finalState: MatchState) {
        val ctx = activeContext ?: return
        val curSave = _careerSave.value
        val penaltyWin = finalState.penaltyHomeScore > finalState.penaltyAwayScore

        if (ctx.isCareerFixture && curSave != null) {
            val (updatedSave, reward) = CareerRepository.processMatchCompletion(
                save = curSave,
                matchTransactionId = ctx.matchId,
                isCupMatch = ctx.isCupMatch,
                playerGoals = finalState.homeScore,
                opponentGoals = finalState.awayScore,
                difficulty = _settings.value.difficulty,
                playerWonPenalties = penaltyWin
            )
            persistCareer(updatedSave)
            _matchReward.value = reward

            viewModelScope.launch(Dispatchers.IO) {
                historyRepo.recordMatch(
                    MatchRecordEntity(
                        matchId = ctx.matchId,
                        timestamp = System.currentTimeMillis(),
                        homeClub = ctx.homeTeam.identity.clubName,
                        awayClub = ctx.awayTeam.identity.clubName,
                        homeScore = finalState.homeScore,
                        awayScore = finalState.awayScore,
                        competition = if (ctx.isCupMatch) curSave.tournament.cupName else curSave.league.division.displayName,
                        coinsEarned = reward.totalCoinsAwarded
                    )
                )
            }
        } else {
            _matchReward.value = MatchRewardResult(
                rewardTransactionId = ctx.matchId,
                baseCompletionCoins = 0,
                winBonusCoins = 0,
                goalBonusCoins = 0,
                cleanSheetBonusCoins = 0,
                stadiumIncomeCoins = 0,
                difficultyMultiplier = _settings.value.difficulty.rewardMultiplier,
                totalCoinsAwarded = 0
            )
        }
    }

    fun exitMatchToHub() {
        activeEngine = null
        activeContext = null
        _isMatchPaused.value = false
        _route.value = if (_careerSave.value != null) AppRoute.CareerDashboard else AppRoute.MainMenu
    }

    fun resetCareer() {
        hasUserMutatedCareer = true
        _careerSave.value = null
        _route.value = AppRoute.MainMenu
        viewModelScope.launch(Dispatchers.IO) {
            ioMutex.withLock { saveManager.deleteCareerSave() }
        }
    }

    private fun persistCareer(save: CareerSave) {
        hasUserMutatedCareer = true
        _careerSave.value = save
        viewModelScope.launch(Dispatchers.IO) {
            ioMutex.withLock { saveManager.saveCareer(save) }
        }
    }
}
