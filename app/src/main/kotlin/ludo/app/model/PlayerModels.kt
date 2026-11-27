package ludo.app.model

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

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
data class PlayerSetupConfig(
    val name: String,
    val color: LudoColor,
)

data class PlayerUiInfo(
    val seat: Int,
    val arm: Int,
    val name: String,
    val color: LudoColor,
)

@Serializable
data class PlayerStandingNav(
    val seat: Int,
    val rank: Int,
    val name: String,
    val color: LudoColor,
    val finishedCount: Int,
)

@Serializable
data class MatchResultsNav(
    val players: List<PlayerSetupConfig>,
    val standings: List<PlayerStandingNav>,
    val totalTurns: Int,
    val totalCaptures: Int,
)

enum class AnimationSpeed(val label: String) {
    NORMAL("Normal"),
    FAST("Fast"),
}
