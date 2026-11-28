package ludo.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import ludo.app.data.GameSaveRepository
import ludo.app.data.InMemoryGameSaveRepository
import ludo.app.model.MatchMode
import ludo.app.ui.game.GameScreen
import ludo.app.ui.game.GameViewModel
import ludo.app.ui.home.HomeScreen
import ludo.app.ui.results.ResultsScreen
import ludo.app.ui.setup.PassAndPlaySetupScreen
import ludo.app.ui.setup.VsBotsSetupScreen

@Composable
fun MainNavigation(
    saveRepository: GameSaveRepository = remember { InMemoryGameSaveRepository() },
) {
    val backStack = rememberNavBackStack(Home)

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<Home> {
                HomeScreen(
                    onPassAndPlayClick = { backStack.add(PassAndPlaySetup) },
                    onPlayVsBotsClick = { backStack.add(VsBotsSetup) },
                )
            }
            entry<PassAndPlaySetup> {
                PassAndPlaySetupScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onStartMatch = { players ->
                        backStack.add(
                            Game(
                                players = players,
                                mode = MatchMode.PASS_AND_PLAY,
                                matchNonce = System.currentTimeMillis(),
                            ),
                        )
                    },
                )
            }
            entry<VsBotsSetup> {
                VsBotsSetupScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onStartMatch = { players ->
                        backStack.add(
                            Game(
                                players = players,
                                mode = MatchMode.VS_BOTS,
                                matchNonce = System.currentTimeMillis(),
                            ),
                        )
                    },
                )
            }
            entry<Game> { key ->
                val gameViewModel: GameViewModel = viewModel(key = "game_${key.matchNonce}") {
                    GameViewModel(
                        playerConfigs = key.players,
                        mode = key.mode,
                        saveRepository = saveRepository,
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
            entry<Results> { key ->
                ResultsScreen(
                    summary = key.summary,
                    onPlayAgain = {
                        if (backStack.lastOrNull() is Results) {
                            backStack.removeLastOrNull()
                        }
                        backStack.add(
                            Game(
                                players = key.summary.players,
                                mode = key.summary.mode,
                                matchNonce = System.currentTimeMillis(),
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
                )
            }
        },
    )
}
