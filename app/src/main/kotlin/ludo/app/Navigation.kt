package ludo.app

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import ludo.app.ui.game.GameScreen
import ludo.app.ui.game.GameViewModel
import ludo.app.ui.home.HomeScreen
import ludo.app.ui.results.ResultsScreen
import ludo.app.ui.setup.PassAndPlaySetupScreen

@Composable
fun MainNavigation() {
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
                )
            }
            entry<PassAndPlaySetup> {
                PassAndPlaySetupScreen(
                    onBack = { backStack.removeLastOrNull() },
                    onStartMatch = { players ->
                        backStack.add(
                            Game(
                                players = players,
                                matchNonce = System.currentTimeMillis(),
                            )
                        )
                    },
                )
            }
            entry<Game> { key ->
                val gameViewModel: GameViewModel = viewModel(key = "game_${key.matchNonce}") {
                    GameViewModel(playerConfigs = key.players)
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
                                matchNonce = System.currentTimeMillis(),
                            )
                        )
                    },
                    onChangeSetup = {
                        if (backStack.lastOrNull() is Results) {
                            backStack.removeLastOrNull()
                        }
                        if (backStack.lastOrNull() != PassAndPlaySetup) {
                            backStack.add(PassAndPlaySetup)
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
