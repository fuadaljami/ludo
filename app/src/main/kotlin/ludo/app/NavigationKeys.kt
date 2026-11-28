package ludo.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import ludo.app.model.MatchMode
import ludo.app.model.MatchResultsNav
import ludo.app.model.PlayerSetupConfig

@Serializable
data object Home : NavKey

@Serializable
data object PassAndPlaySetup : NavKey

@Serializable
data object VsBotsSetup : NavKey

@Serializable
data object Settings : NavKey

@Serializable
data class Game(
    val players: List<PlayerSetupConfig>,
    val mode: MatchMode = MatchMode.PASS_AND_PLAY,
    val matchNonce: Long,
    val isResume: Boolean = false,
) : NavKey

@Serializable
data class Results(
    val summary: MatchResultsNav,
) : NavKey
