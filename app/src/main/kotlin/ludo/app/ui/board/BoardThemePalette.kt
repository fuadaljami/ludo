package ludo.app.ui.board

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import ludo.app.model.BoardTheme
import ludo.app.model.LudoColor

@Immutable
data class ActiveTurnBannerColors(
    val backgroundColor: Color,
    val borderColor: Color,
    val contentColor: Color,
    val turnPillBackgroundColor: Color,
    val turnPillTextColor: Color,
)

@Immutable
data class ThemedSwitchPalette(
    val checkedThumbColor: Color,
    val checkedTrackColor: Color,
    val checkedBorderColor: Color,
    val uncheckedThumbColor: Color,
    val uncheckedTrackColor: Color,
    val uncheckedBorderColor: Color,
    val disabledCheckedThumbColor: Color,
    val disabledCheckedTrackColor: Color,
    val disabledCheckedBorderColor: Color,
    val disabledUncheckedThumbColor: Color,
    val disabledUncheckedTrackColor: Color,
    val disabledUncheckedBorderColor: Color,
)

/**
 * Immutable visual palette driving the 2.5D vector board, full-bleed themed backdrops,
 * in-yard HUD, pressable 2.5D buttons, and theme swatch previews.
 */
@Immutable
data class BoardThemePalette(
    val theme: BoardTheme,
    val backdropColor: Color,
    val backdropBottomColor: Color,
    val backdropAccentColor: Color,
    val onBackdropTextPrimary: Color,
    val onBackdropTextSecondary: Color,
    val boardFrameColor: Color,
    val boardFrameBorderColor: Color,
    val boardSlabLipColor: Color,
    val boardBevelHighlightColor: Color,
    val bridgeWoodColor: Color?,
    val bridgePlankLineColor: Color?,
    val trackTilePrimary: Color,
    val trackTileAlternate: Color,
    val trackTileBorder: Color,
    val trackTileLipColor: Color?,
    val starTileBackground: Color,
    val starIconColor: Color,
    val yardCardBackground: Color,
    val yardCardActiveBackground: Color,
    val yardSocketFill: Color,
    val yardInnerFrameColor: Color,
    val yardLabelPrimary: Color,
    val yardLabelSecondary: Color,
    val centerFinishStroke: Color,
    val pawnOutlineColor: Color,
    val pawnRimColor: Color,
    val pawnShadowColor: Color,
    val legalHighlightRing: Color,
    val legalHighlightGlow: Color,
    val dieFaceBackground: Color,
    val dieLipColor: Color,
    val dieBorderColor: Color,
    val diePipColor: Color,
    val hudSurfaceColor: Color,
    val hudSurfaceBorderColor: Color,
    val hudSurfaceLipColor: Color,
    val hudPrimaryText: Color,
    val hudSecondaryText: Color,
    val primaryActionColor: Color,
    val primaryActionLipColor: Color,
    val onPrimaryActionText: Color,
    val secondaryActionColor: Color,
    val secondaryActionLipColor: Color,
    val onSecondaryActionText: Color,
) {
    companion object {
        val RoyalCourtyard = BoardThemePalette(
            theme = BoardTheme.ROYAL_COURTYARD,
            backdropColor = Color(0xFF0C7482),
            backdropBottomColor = Color(0xFF074C57),
            backdropAccentColor = Color(0xFF28C2D1),
            onBackdropTextPrimary = Color(0xFFFFFFFF),
            onBackdropTextSecondary = Color(0xFFE0F7FA),
            boardFrameColor = Color(0xFF0E7D8C),
            boardFrameBorderColor = Color(0xFF06424B),
            boardSlabLipColor = Color(0xFF05363E),
            boardBevelHighlightColor = Color(0x66FFFFFF),
            bridgeWoodColor = Color(0xFF9C6635),
            bridgePlankLineColor = Color(0xFF5A3716),
            trackTilePrimary = Color(0xFFF8EBD0),
            trackTileAlternate = Color(0xFFEBD4AA),
            trackTileBorder = Color(0xFF8B6F47),
            trackTileLipColor = Color(0xFFC5A879),
            starTileBackground = Color(0xFFE4CD9F),
            starIconColor = Color(0xFF533B1C),
            yardCardBackground = Color(0xFFFFFBF2),
            yardCardActiveBackground = Color(0xFFFFFFFF),
            yardSocketFill = Color(0xFFF2E6CE),
            yardInnerFrameColor = Color(0xFFFFF8E8),
            yardLabelPrimary = Color(0xFF1A1C1E),
            yardLabelSecondary = Color(0xFF43484E),
            centerFinishStroke = Color(0xFFFFFFFF),
            pawnOutlineColor = Color(0xFF14181F),
            pawnRimColor = Color(0xFFFFFFFF),
            pawnShadowColor = Color(0x52000000),
            legalHighlightRing = Color(0xFF111827),
            legalHighlightGlow = Color(0xFFFBBF24),
            dieFaceBackground = Color(0xFFFFFFFF),
            dieLipColor = Color(0xFFCBD5E1),
            dieBorderColor = Color(0xFF1E293B),
            diePipColor = Color(0xFF111827),
            hudSurfaceColor = Color(0xFFFDF8EE),
            hudSurfaceBorderColor = Color(0xFFD6C29F),
            hudSurfaceLipColor = Color(0xFFC5AE84),
            hudPrimaryText = Color(0xFF1A1C1E),
            hudSecondaryText = Color(0xFF474C52),
            primaryActionColor = Color(0xFFF59E0B),
            primaryActionLipColor = Color(0xFFB45309),
            onPrimaryActionText = Color(0xFF1A1200),
            secondaryActionColor = Color(0xFF0369A1),
            secondaryActionLipColor = Color(0xFF0C4A6E),
            onSecondaryActionText = Color(0xFFFFFFFF),
        )

        val ClassicVibrant = BoardThemePalette(
            theme = BoardTheme.CLASSIC_VIBRANT,
            backdropColor = Color(0xFF1D4ED8),
            backdropBottomColor = Color(0xFF102B7A),
            backdropAccentColor = Color(0xFF60A5FA),
            onBackdropTextPrimary = Color(0xFFFFFFFF),
            onBackdropTextSecondary = Color(0xFFDBEAFE),
            boardFrameColor = Color(0xFFFFFFFF),
            boardFrameBorderColor = Color(0xFF1E3A8A),
            boardSlabLipColor = Color(0xFF94A3B8),
            boardBevelHighlightColor = Color(0xCCFFFFFF),
            bridgeWoodColor = null,
            bridgePlankLineColor = null,
            trackTilePrimary = Color(0xFFFFFFFF),
            trackTileAlternate = Color(0xFFEEF4FC),
            trackTileBorder = Color(0xFF64748B),
            trackTileLipColor = Color(0xFFCBD5E1),
            starTileBackground = Color(0xFFFEF3C7),
            starIconColor = Color(0xFF92400E),
            yardCardBackground = Color(0xFFFFFFFF),
            yardCardActiveBackground = Color(0xFFFFFFFF),
            yardSocketFill = Color(0xFFEFF4FA),
            yardInnerFrameColor = Color(0xFFFFFFFF),
            yardLabelPrimary = Color(0xFF111827),
            yardLabelSecondary = Color(0xFF374151),
            centerFinishStroke = Color(0xFFFFFFFF),
            pawnOutlineColor = Color(0xFF14181F),
            pawnRimColor = Color(0xFFFFFFFF),
            pawnShadowColor = Color(0x4D000000),
            legalHighlightRing = Color(0xFF111827),
            legalHighlightGlow = Color(0xFFF59E0B),
            dieFaceBackground = Color(0xFFFFFFFF),
            dieLipColor = Color(0xFFCBD5E1),
            dieBorderColor = Color(0xFF1E293B),
            diePipColor = Color(0xFF111827),
            hudSurfaceColor = Color(0xFFFFFFFF),
            hudSurfaceBorderColor = Color(0xFF93C5FD),
            hudSurfaceLipColor = Color(0xFFCBD5E1),
            hudPrimaryText = Color(0xFF111827),
            hudSecondaryText = Color(0xFF374151),
            primaryActionColor = Color(0xFF15803D),
            primaryActionLipColor = Color(0xFF14532D),
            onPrimaryActionText = Color(0xFFFFFFFF),
            secondaryActionColor = Color(0xFFF59E0B),
            secondaryActionLipColor = Color(0xFFB45309),
            onSecondaryActionText = Color(0xFF1A1200),
        )

        val GoldenParlor = BoardThemePalette(
            theme = BoardTheme.GOLDEN_PARLOR,
            backdropColor = Color(0xFF0B5D3E),
            backdropBottomColor = Color(0xFF053824),
            backdropAccentColor = Color(0xFFE6B84C),
            onBackdropTextPrimary = Color(0xFFFFFBF0),
            onBackdropTextSecondary = Color(0xFFFEF3C7),
            boardFrameColor = Color(0xFFE7C770),
            boardFrameBorderColor = Color(0xFF6B4D0D),
            boardSlabLipColor = Color(0xFF9B7218),
            boardBevelHighlightColor = Color(0xB3FFFBEB),
            bridgeWoodColor = null,
            bridgePlankLineColor = null,
            trackTilePrimary = Color(0xFFFFFAEC),
            trackTileAlternate = Color(0xFFF6E7C1),
            trackTileBorder = Color(0xFF8E6D25),
            trackTileLipColor = Color(0xFFCFA752),
            starTileBackground = Color(0xFFF2D68A),
            starIconColor = Color(0xFF5A3E08),
            yardCardBackground = Color(0xFFFFFCF3),
            yardCardActiveBackground = Color(0xFFFFFFFF),
            yardSocketFill = Color(0xFFF3E4BE),
            yardInnerFrameColor = Color(0xFFFFF3C4),
            yardLabelPrimary = Color(0xFF1F1A0E),
            yardLabelSecondary = Color(0xFF4A4028),
            centerFinishStroke = Color(0xFFFFF8E1),
            pawnOutlineColor = Color(0xFF1A1408),
            pawnRimColor = Color(0xFFFFFFFF),
            pawnShadowColor = Color(0x52000000),
            legalHighlightRing = Color(0xFF1A1408),
            legalHighlightGlow = Color(0xFFF59E0B),
            dieFaceBackground = Color(0xFFFFFFFF),
            dieLipColor = Color(0xFFD6C396),
            dieBorderColor = Color(0xFF4A3712),
            diePipColor = Color(0xFF111827),
            hudSurfaceColor = Color(0xFFFFFAEE),
            hudSurfaceBorderColor = Color(0xFFD4A437),
            hudSurfaceLipColor = Color(0xFFC29B3F),
            hudPrimaryText = Color(0xFF1F1A0E),
            hudSecondaryText = Color(0xFF4A4028),
            primaryActionColor = Color(0xFFF59E0B),
            primaryActionLipColor = Color(0xFFB45309),
            onPrimaryActionText = Color(0xFF1A1200),
            secondaryActionColor = Color(0xFF10B981),
            secondaryActionLipColor = Color(0xFF047857),
            onSecondaryActionText = Color(0xFF022C22),
        )

        fun forTheme(theme: BoardTheme): BoardThemePalette = when (theme) {
            BoardTheme.ROYAL_COURTYARD -> RoyalCourtyard
            BoardTheme.CLASSIC_VIBRANT -> ClassicVibrant
            BoardTheme.GOLDEN_PARLOR -> GoldenParlor
        }

        fun switchPaletteFor(theme: BoardTheme): ThemedSwitchPalette {
            val (checkedTrack, checkedBorder) = when (theme) {
                BoardTheme.CLASSIC_VIBRANT -> Color(0xFF15803D) to Color(0xFF0F592B)
                BoardTheme.ROYAL_COURTYARD -> Color(0xFF0F766E) to Color(0xFF0A524C)
                BoardTheme.GOLDEN_PARLOR -> Color(0xFFB45309) to Color(0xFF7D3A06)
            }
            return ThemedSwitchPalette(
                checkedThumbColor = Color(0xFFFFFFFF),
                checkedTrackColor = checkedTrack,
                checkedBorderColor = checkedBorder,
                uncheckedThumbColor = Color(0xFF334155),
                uncheckedTrackColor = Color(0xFFE2E8F0),
                uncheckedBorderColor = Color(0xFF475569),
                disabledCheckedThumbColor = Color(0xFFF8FAFC),
                disabledCheckedTrackColor = Color(0xFF475569),
                disabledCheckedBorderColor = Color(0xFF334155),
                disabledUncheckedThumbColor = Color(0xFF475569),
                disabledUncheckedTrackColor = Color(0xFFCBD5E1),
                disabledUncheckedBorderColor = Color(0xFF64748B),
            )
        }

        fun activeTurnBannerColors(color: LudoColor, theme: BoardTheme): ActiveTurnBannerColors =
            when (color) {
                LudoColor.RED -> ActiveTurnBannerColors(
                    backgroundColor = Color(0xFFB83E00),
                    borderColor = Color(0xFF7A2600),
                    contentColor = Color(0xFFFFFFFF),
                    turnPillBackgroundColor = Color(0xFFFCE6D6),
                    turnPillTextColor = Color(0xFF1A1C1E),
                )
                LudoColor.GREEN -> ActiveTurnBannerColors(
                    backgroundColor = Color(0xFF007A59),
                    borderColor = Color(0xFF004F3A),
                    contentColor = Color(0xFFFFFFFF),
                    turnPillBackgroundColor = Color(0xFFD8F4EC),
                    turnPillTextColor = Color(0xFF1A1C1E),
                )
                LudoColor.YELLOW -> ActiveTurnBannerColors(
                    backgroundColor = Color(0xFFE69F00),
                    borderColor = Color(0xFF8C5A00),
                    contentColor = Color(0xFF1F1600),
                    turnPillBackgroundColor = Color(0xFFFCF0D2),
                    turnPillTextColor = Color(0xFF1F1600),
                )
                LudoColor.BLUE -> ActiveTurnBannerColors(
                    backgroundColor = Color(0xFF006AA6),
                    borderColor = Color(0xFF00456E),
                    contentColor = Color(0xFFFFFFFF),
                    turnPillBackgroundColor = Color(0xFFD6EBF7),
                    turnPillTextColor = Color(0xFF1A1C1E),
                )
            }
    }
}
