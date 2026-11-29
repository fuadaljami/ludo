package ludo.app.model

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import ludo.ai.AiTier

/**
 * Distinct token marker shapes for color-blind accessibility (Spec Section 10.2).
 */
enum class TokenMarker {
    CIRCLE,
    TRIANGLE,
    DIAMOND,
    SQUARE,
}

/**
 * Color-blind-safe player palette derived from Okabe-Ito high-contrast hues,
 * paired with distinct [TokenMarker] shapes and human-readable names.
 */
@Serializable
enum class LudoColor(
    val displayName: String,
    val fillArgb: Long,
    val tintArgb: Long,
    val onFillArgb: Long,
    val marker: TokenMarker,
) {
    RED(
        displayName = "Red",
        fillArgb = 0xFFD55E00L,
        tintArgb = 0xFFFCE6D6L,
        onFillArgb = 0xFFFFFFFFL,
        marker = TokenMarker.CIRCLE,
    ),
    GREEN(
        displayName = "Green",
        fillArgb = 0xFF009E73L,
        tintArgb = 0xFFD8F4ECL,
        onFillArgb = 0xFFFFFFFFL,
        marker = TokenMarker.TRIANGLE,
    ),
    YELLOW(
        displayName = "Gold",
        fillArgb = 0xFFE69F00L,
        tintArgb = 0xFFFCF0D2L,
        onFillArgb = 0xFF2B1D00L,
        marker = TokenMarker.DIAMOND,
    ),
    BLUE(
        displayName = "Blue",
        fillArgb = 0xFF0072B2L,
        tintArgb = 0xFFD6EBF7L,
        onFillArgb = 0xFFFFFFFFL,
        marker = TokenMarker.SQUARE,
    );

    val fillColor: Color get() = Color(fillArgb)
    val tintColor: Color get() = Color(tintArgb)
    val onFillColor: Color get() = Color(onFillArgb)
}

@Serializable
enum class BotDifficulty(
    val label: String,
    val shortLabel: String,
    val aiTier: AiTier,
) {
    EASY("Easy", "Easy", AiTier.EASY),
    MEDIUM("Medium", "Med", AiTier.MEDIUM),
    HARD("Hard", "Hard", AiTier.HARD),
}

@Serializable
sealed interface PlayerController {
    @Serializable
    data object Human : PlayerController

    @Serializable
    data class Bot(val difficulty: BotDifficulty) : PlayerController
}

@Serializable
enum class MatchMode {
    PASS_AND_PLAY,
    VS_BOTS,
}

@Serializable
data class PlayerSetupConfig(
    val name: String,
    val color: LudoColor,
    val controller: PlayerController = PlayerController.Human,
)

data class PlayerUiInfo(
    val seat: Int,
    val arm: Int,
    val name: String,
    val color: LudoColor,
    val controller: PlayerController = PlayerController.Human,
)

@Serializable
data class PlayerStandingNav(
    val seat: Int,
    val rank: Int,
    val name: String,
    val color: LudoColor,
    val finishedCount: Int,
    val controller: PlayerController = PlayerController.Human,
)

@Serializable
data class MatchResultsNav(
    val players: List<PlayerSetupConfig>,
    val standings: List<PlayerStandingNav>,
    val totalTurns: Int,
    val totalCaptures: Int,
    val mode: MatchMode = MatchMode.PASS_AND_PLAY,
)

@Serializable
enum class AnimationSpeed(val label: String) {
    NORMAL("Normal"),
    FAST("Fast"),
}

@Serializable
enum class AvatarStyle(val displayName: String) {
    MASCOTS("Cute Mascots"),
    PORTRAITS("Human Portraits"),
}

@Serializable
enum class BoardTheme(
    val displayName: String,
    val description: String,
) {
    ROYAL_COURTYARD("Royal Courtyard", "Turquoise water courtyard, sandy tiles & timber bridges"),
    CLASSIC_VIBRANT("Classic Vibrant", "Crisp white board on royal blue with glossy yards"),
    GOLDEN_PARLOR("Golden Parlor", "Emerald & gold tabletop with warm cream tiles"),
}

fun possessiveTurnLabel(name: String): String =
    if (name.equals("You", ignoreCase = true)) "Your turn" else "$name's turn"

fun winHeadlineLabel(name: String): String =
    if (name.equals("You", ignoreCase = true)) "You Win!" else "$name Wins!"

fun winBannerLabel(name: String): String =
    if (name.equals("You", ignoreCase = true)) "You win!" else "$name wins!"

data class AppSettings(
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    val autoPlaySingleMove: Boolean = true,
    val boardTheme: BoardTheme = BoardTheme.ROYAL_COURTYARD,
    val avatarStyle: AvatarStyle = AvatarStyle.MASCOTS,
)
