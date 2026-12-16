package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.CareerDashboardScreen
import com.example.ui.screens.ClubCreationScreen
import com.example.ui.screens.LeagueCupScreen
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MatchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SquadManagementScreen
import com.example.ui.screens.StadiumUpgradeScreen
import com.example.ui.screens.TransferMarketScreen
import com.example.ui.theme.ApexElevenTheme
import com.example.viewmodel.AppRoute
import com.example.viewmodel.GameViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ApexElevenTheme {
                val vm: GameViewModel = viewModel()
                val route by vm.route.collectAsStateWithLifecycle()
                val career by vm.careerSave.collectAsStateWithLifecycle()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val matchHud by vm.matchHud.collectAsStateWithLifecycle()
                val matchRadar by vm.matchRadar.collectAsStateWithLifecycle()
                val matchReward by vm.matchReward.collectAsStateWithLifecycle()
                val isMatchPaused by vm.isMatchPaused.collectAsStateWithLifecycle()
                val recentMatches by vm.recentMatches.collectAsStateWithLifecycle()
                val statusMsg by vm.statusMessage.collectAsStateWithLifecycle()

                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(statusMsg) {
                    val msg = statusMsg
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg)
                        vm.clearStatusMessage()
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    modifier = Modifier.fillMaxSize()
                ) { _ ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(targetState = route, label = "route_transition") { current ->
                            when (current) {
                                AppRoute.MainMenu -> MainMenuScreen(
                                    careerSave = career,
                                    onContinueCareer = { vm.navigateTo(AppRoute.CareerDashboard) },
                                    onNewCareer = { vm.navigateTo(AppRoute.ClubCreation) },
                                    onQuickMatch = { vm.startQuickExhibitionMatch() },
                                    onOpenSettings = { vm.navigateTo(AppRoute.Settings) }
                                )

                                AppRoute.ClubCreation -> ClubCreationScreen(
                                    onBack = { vm.navigateTo(AppRoute.MainMenu) },
                                    onCreateClub = { id, stadiumName -> vm.createCareer(id, stadiumName) }
                                )

                                AppRoute.CareerDashboard -> {
                                    val save = career
                                    if (save == null) {
                                        MainMenuScreen(
                                            careerSave = null,
                                            onContinueCareer = {},
                                            onNewCareer = { vm.navigateTo(AppRoute.ClubCreation) },
                                            onQuickMatch = { vm.startQuickExhibitionMatch() },
                                            onOpenSettings = { vm.navigateTo(AppRoute.Settings) }
                                        )
                                    } else {
                                        CareerDashboardScreen(
                                            save = save,
                                            recentMatches = recentMatches,
                                            onBackToMenu = { vm.navigateTo(AppRoute.MainMenu) },
                                            onPlayLeagueMatch = { vm.startNextCareerLeagueMatch() },
                                            onPlayCupMatch = { vm.startNextCupMatch() },
                                            onOpenSquad = { vm.navigateTo(AppRoute.SquadManagement) },
                                            onOpenTransfers = { vm.navigateTo(AppRoute.TransferMarket) },
                                            onOpenLeagueCup = { vm.navigateTo(AppRoute.LeagueCup) },
                                            onOpenStadium = { vm.navigateTo(AppRoute.StadiumUpgrade) },
                                            onRecoverSquad = { vm.recoverFitness(fullTeamBoost = true) },
                                            onOpenSettings = { vm.navigateTo(AppRoute.Settings) }
                                        )
                                    }
                                }

                                AppRoute.SquadManagement -> {
                                    val save = career
                                    if (save != null) {
                                        SquadManagementScreen(
                                            save = save,
                                            onBack = { vm.navigateTo(AppRoute.CareerDashboard) },
                                            onSelectFormation = { vm.setFormation(it) },
                                            onSwapPlayers = { a, b -> vm.swapPlayers(a, b) },
                                            onTrainPlayer = { vm.trainPlayer(it) }
                                        )
                                    }
                                }

                                AppRoute.TransferMarket -> {
                                    val save = career
                                    if (save != null) {
                                        TransferMarketScreen(
                                            save = save,
                                            onBack = { vm.navigateTo(AppRoute.CareerDashboard) },
                                            onBuyPlayer = { vm.buyPlayer(it) },
                                            onSellPlayer = { vm.sellPlayer(it) }
                                        )
                                    }
                                }

                                AppRoute.LeagueCup -> {
                                    val save = career
                                    if (save != null) {
                                        LeagueCupScreen(
                                            save = save,
                                            onBack = { vm.navigateTo(AppRoute.CareerDashboard) }
                                        )
                                    }
                                }

                                AppRoute.StadiumUpgrade -> {
                                    val save = career
                                    if (save != null) {
                                        StadiumUpgradeScreen(
                                            save = save,
                                            graphicsPreset = settings.graphicsPreset,
                                            onBack = { vm.navigateTo(AppRoute.CareerDashboard) },
                                            onUpgradeSection = { vm.upgradeStadium(it) }
                                        )
                                    }
                                }

                                AppRoute.Match -> {
                                    val homeCode = career?.playerClub?.identity?.shortCode ?: "AVE"
                                    val bench = career?.playerClub?.benchPlayers().orEmpty()
                                    MatchScreen(
                                        homeShortCode = homeCode,
                                        awayShortCode = "OPP",
                                        matchHud = matchHud,
                                        matchRadar = matchRadar,
                                        matchReward = matchReward,
                                        isPaused = isMatchPaused,
                                        settings = settings,
                                        benchPlayers = bench,
                                        snapshotProvider = { vm.getRenderSnapshot() },
                                        playersProvider = { vm.getActivePlayersForMatch() },
                                        onSimulationTick = { dt -> vm.onMatchSimulationTick(dt) },
                                        onJoystickMove = { x, z, sp -> vm.updateContinuousControls(x, z, sp) },
                                        onPassOrSwitch = { p -> vm.triggerPassOrSwitch(p) },
                                        onCrossOrSlide = { p -> vm.triggerCrossOrSlide(p) },
                                        onShootOrTackle = { p, c -> vm.triggerShootOrTackle(p, c) },
                                        onTogglePause = { vm.togglePauseMatch(it) },
                                        onResumeSecondHalf = { vm.resumeSecondHalf() },
                                        onTakePenalty = { vm.takePenaltyKick(it) },
                                        onSubstitute = { outId, inId -> vm.substituteInMatch(outId, inId) },
                                        onExitMatch = { vm.exitMatchToHub() }
                                    )
                                }

                                AppRoute.Settings -> SettingsScreen(
                                    settings = settings,
                                    hasCareer = career != null,
                                    onBack = {
                                        vm.navigateTo(
                                            if (career != null) AppRoute.CareerDashboard else AppRoute.MainMenu
                                        )
                                    },
                                    onUpdateSettings = { vm.updateSettings(it) },
                                    onResetCareer = { vm.resetCareer() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
