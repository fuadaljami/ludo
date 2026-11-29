package ludo.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ludo.app.audio.AndroidHapticFeedbackPlayer
import ludo.app.audio.HapticFeedbackPlayer
import ludo.app.audio.SoundEffect
import ludo.app.audio.SoundPlayer
import ludo.app.audio.SoundPoolSoundPlayer
import ludo.app.data.AppRepositories
import ludo.app.data.AppSaveState
import ludo.app.data.GameSaveRepository
import ludo.app.data.SaveLoadResult
import ludo.app.data.SettingsRepository
import ludo.app.model.AppSettings
import ludo.app.model.MatchMode
import ludo.app.ui.components.LocalUiClickSound
import ludo.app.ui.game.GameScreen
import ludo.app.ui.game.GameViewModel
import ludo.app.ui.home.HomeScreen
import ludo.app.ui.results.ResultsScreen
import ludo.app.ui.settings.SettingsScreen
import ludo.app.ui.setup.PassAndPlaySetupScreen
import ludo.app.ui.setup.VsBotsSetupScreen

private data class ResolvedGameInit(
    val initialSave: AppSaveState?,
    val initialSettings: AppSettings,
    val instanceNonce: Long,
)

@Composable
fun MainNavigation(
    saveRepository: GameSaveRepository? = null,
    settingsRepository: SettingsRepository? = null,
    soundPlayerFactory: (() -> SoundPlayer)? = null,
    hapticPlayer: HapticFeedbackPlayer? = null,
) {
    val context = LocalContext.current.applicationContext
    val resolvedSaveRepo = saveRepository ?: remember(context) {
        AppRepositories.saveRepository(context)
    }
    val resolvedSettingsRepo = settingsRepository ?: remember(context) {
        AppRepositories.settingsRepository(context)
    }
    val resolvedSoundFactory: () -> SoundPlayer = soundPlayerFactory ?: remember(context) {
        { SoundPoolSoundPlayer(context) }
    }
    val resolvedHapticPlayer = hapticPlayer ?: remember(context) {
        AndroidHapticFeedbackPlayer(context)
    }

    val backStack = rememberNavBackStack(Home)
    val coroutineScope = rememberCoroutineScope()
    val hasResumableSave by resolvedSaveRepo.hasValidSave.collectAsStateWithLifecycle(initialValue = false)
    val currentSettings by resolvedSettingsRepo.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    var homeNotice by remember { mutableStateOf<String?>(null) }
    var pendingResumeSave by remember { mutableStateOf<AppSaveState?>(null) }

    val uiSoundPlayer = remember(resolvedSoundFactory) { resolvedSoundFactory() }
    LaunchedEffect(uiSoundPlayer, currentSettings.soundEnabled) {
        uiSoundPlayer.setMuted(!currentSettings.soundEnabled)
    }
    DisposableEffect(uiSoundPlayer) {
        onDispose { uiSoundPlayer.release() }
    }
    val playUiClick = remember(uiSoundPlayer, currentSettings.soundEnabled) {
        {
            if (currentSettings.soundEnabled) {
                uiSoundPlayer.play(SoundEffect.UI_CLICK)
            }
        }
    }

    CompositionLocalProvider(LocalUiClickSound provides playUiClick) {
        NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<Home> {
                LaunchedEffect(Unit) {
                    if (backStack.lastOrNull() == Home) {
                        when (val check = resolvedSaveRepo.load()) {
                            is SaveLoadResult.InvalidDiscarded -> homeNotice = check.reason
                            SaveLoadResult.Empty, is SaveLoadResult.Valid -> Unit
                        }
                    }
                }
                HomeScreen(
                    hasResumableSave = hasResumableSave,
                    noticeMessage = homeNotice,
                    onDismissNotice = { homeNotice = null },
                    onPassAndPlayClick = { backStack.add(PassAndPlaySetup) },
                    onPlayVsBotsClick = { backStack.add(VsBotsSetup) },
                    onResumeClick = {
                        coroutineScope.launch {
                            when (val loaded = resolvedSaveRepo.load()) {
                                is SaveLoadResult.Valid -> {
                                    pendingResumeSave = loaded.state
                                    backStack.add(
                                        Game(
                                            players = loaded.state.players,
                                            mode = loaded.state.mode,
                                            matchNonce = loaded.state.matchId,
                                            isResume = true,
                                        ),
                                    )
                                }
                                is SaveLoadResult.InvalidDiscarded -> {
                                    homeNotice = loaded.reason
                                }
                                SaveLoadResult.Empty -> {
                                    homeNotice = "No saved match found."
                                }
                            }
                        }
                    },
                    onSettingsClick = { backStack.add(Settings) },
                    boardTheme = currentSettings.boardTheme,
                )
            }
            entry<Settings> {
                SettingsScreen(
                    settings = currentSettings,
                    onBack = { backStack.removeLastOrNull() },
                    onToggleSound = { enabled ->
                        coroutineScope.launch { resolvedSettingsRepo.setSoundEnabled(enabled) }
                    },
                    onToggleHaptics = { enabled ->
                        coroutineScope.launch { resolvedSettingsRepo.setHapticsEnabled(enabled) }
                    },
                    onSelectSpeed = { speed ->
                        coroutineScope.launch { resolvedSettingsRepo.setAnimationSpeed(speed) }
                    },
                    onToggleAutoPlay = { enabled ->
                        coroutineScope.launch { resolvedSettingsRepo.setAutoPlaySingleMove(enabled) }
                    },
                    onSelectTheme = { theme ->
                        coroutineScope.launch { resolvedSettingsRepo.setBoardTheme(theme) }
                    },
                    onSelectAvatarStyle = { style ->
                        coroutineScope.launch { resolvedSettingsRepo.setAvatarStyle(style) }
                    },
                )
            }
            entry<PassAndPlaySetup> {
                PassAndPlaySetupScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onStartMatch = { players ->
                        pendingResumeSave = null
                        backStack.add(
                            Game(
                                players = players,
                                mode = MatchMode.PASS_AND_PLAY,
                                matchNonce = System.currentTimeMillis(),
                                isResume = false,
                            ),
                        )
                    },
                    boardTheme = currentSettings.boardTheme,
                    avatarStyle = currentSettings.avatarStyle,
                )
            }
            entry<VsBotsSetup> {
                VsBotsSetupScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onStartMatch = { players ->
                        pendingResumeSave = null
                        backStack.add(
                            Game(
                                players = players,
                                mode = MatchMode.VS_BOTS,
                                matchNonce = System.currentTimeMillis(),
                                isResume = false,
                            ),
                        )
                    },
                    boardTheme = currentSettings.boardTheme,
                    avatarStyle = currentSettings.avatarStyle,
                )
            }
            entry<Game> { key ->
                var resolvedInit by remember(key.matchNonce) { mutableStateOf<ResolvedGameInit?>(null) }

                LaunchedEffect(key.matchNonce) {
                    if (resolvedInit != null) return@LaunchedEffect
                    val settingsSnapshot = resolvedSettingsRepo.settings.first()
                    val candidateFromPending = pendingResumeSave?.takeIf {
                        key.isResume && it.matchId == key.matchNonce
                    }
                    if (candidateFromPending != null) {
                        pendingResumeSave = null
                        resolvedInit = ResolvedGameInit(
                            initialSave = candidateFromPending,
                            initialSettings = settingsSnapshot,
                            instanceNonce = key.matchNonce,
                        )
                        return@LaunchedEffect
                    }

                    val loaded = resolvedSaveRepo.load()
                    when (loaded) {
                        is SaveLoadResult.Valid -> {
                            val matchesThisGame = key.isResume || loaded.state.matchId == key.matchNonce
                            if (matchesThisGame) {
                                resolvedInit = ResolvedGameInit(
                                    initialSave = loaded.state,
                                    initialSettings = settingsSnapshot,
                                    instanceNonce = key.matchNonce,
                                )
                            } else {
                                resolvedSaveRepo.clear()
                                resolvedInit = ResolvedGameInit(
                                    initialSave = null,
                                    initialSettings = settingsSnapshot,
                                    instanceNonce = key.matchNonce,
                                )
                            }
                        }
                        is SaveLoadResult.InvalidDiscarded -> {
                            if (key.isResume) {
                                homeNotice = loaded.reason
                                while (backStack.size > 1) {
                                    backStack.removeLastOrNull()
                                }
                            } else {
                                resolvedInit = ResolvedGameInit(
                                    initialSave = null,
                                    initialSettings = settingsSnapshot,
                                    instanceNonce = key.matchNonce,
                                )
                            }
                        }
                        SaveLoadResult.Empty -> {
                            resolvedInit = ResolvedGameInit(
                                initialSave = null,
                                initialSettings = settingsSnapshot,
                                instanceNonce = key.matchNonce,
                            )
                        }
                    }
                }

                val ready = resolvedInit
                if (ready == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val gameViewModel: GameViewModel = viewModel(key = "game_${ready.instanceNonce}") {
                        GameViewModel(
                            playerConfigs = ready.initialSave?.players ?: key.players,
                            mode = ready.initialSave?.mode ?: key.mode,
                            matchId = ready.instanceNonce,
                            saveRepository = resolvedSaveRepo,
                            settingsRepository = resolvedSettingsRepo,
                            soundPlayer = resolvedSoundFactory(),
                            hapticPlayer = resolvedHapticPlayer,
                            initialSave = ready.initialSave,
                            initialSettings = ready.initialSettings,
                        )
                    }
                    GameScreen(
                        viewModel = gameViewModel,
                        onQuitToHome = {
                            while (backStack.size > 1) {
                                backStack.removeLastOrNull()
                            }
                        },
                        onMatchCompleted = { results ->
                            if (backStack.lastOrNull() is Game) {
                                backStack.removeLastOrNull()
                            }
                            backStack.add(Results(results))
                        },
                    )
                }
            }
            entry<Results> { key ->
                ResultsScreen(
                    summary = key.summary,
                    onPlayAgain = {
                        pendingResumeSave = null
                        if (backStack.lastOrNull() is Results) {
                            backStack.removeLastOrNull()
                        }
                        backStack.add(
                            Game(
                                players = key.summary.players,
                                mode = key.summary.mode,
                                matchNonce = System.currentTimeMillis(),
                                isResume = false,
                            ),
                        )
                    },
                    onChangeSetup = {
                        if (backStack.lastOrNull() is Results) {
                            backStack.removeLastOrNull()
                        }
                        val targetSetup = when (key.summary.mode) {
                            MatchMode.PASS_AND_PLAY -> PassAndPlaySetup
                            MatchMode.VS_BOTS -> VsBotsSetup
                        }
                        if (backStack.lastOrNull() != targetSetup) {
                            backStack.add(targetSetup)
                        }
                    },
                    onHome = {
                        while (backStack.size > 1) {
                            backStack.removeLastOrNull()
                        }
                    },
                    boardTheme = currentSettings.boardTheme,
                    avatarStyle = currentSettings.avatarStyle,
                )
            }
        },
    )
    }
}
