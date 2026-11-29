package ludo.app.ui.board

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import ludo.app.model.BoardTheme
import ludo.app.model.LudoColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardThemeContrastTest {

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        val lighter = max(la, lb)
        val darker = min(la, lb)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun assertWcagAaText(fg: Color, bg: Color, label: String) {
        val ratio = contrastRatio(fg, bg)
        assertTrue("$label contrast $ratio < 4.5:1 (WCAG AA)", ratio >= 4.5)
    }

    private fun assertNonTextContrast(fg: Color, bg: Color, label: String) {
        val ratio = contrastRatio(fg, bg)
        assertTrue("$label non-text contrast $ratio < 3.0:1", ratio >= 3.0)
    }

    @Test
    fun allThreeBoardThemes_meetWcagAaTextAndNonTextTokenContrast() {
        assertEquals(
            setOf(BoardTheme.ROYAL_COURTYARD, BoardTheme.CLASSIC_VIBRANT, BoardTheme.GOLDEN_PARLOR),
            BoardTheme.entries.toSet(),
        )
        for (theme in BoardTheme.entries) {
            val p = BoardThemePalette.forTheme(theme)
            val prefix = theme.name

            // 1. WCAG AA text-on-surface contrast (>= 4.5:1)
            assertWcagAaText(p.yardLabelPrimary, p.yardCardBackground, "$prefix yardLabelPrimary/card")
            assertWcagAaText(p.yardLabelPrimary, p.yardCardActiveBackground, "$prefix yardLabelPrimary/activeCard")
            assertWcagAaText(p.yardLabelSecondary, p.yardCardBackground, "$prefix yardLabelSecondary/card")
            assertWcagAaText(p.yardLabelSecondary, p.yardCardActiveBackground, "$prefix yardLabelSecondary/activeCard")
            assertWcagAaText(p.hudPrimaryText, p.hudSurfaceColor, "$prefix hudPrimary/hudSurface")
            assertWcagAaText(p.hudSecondaryText, p.hudSurfaceColor, "$prefix hudSecondary/hudSurface")
            assertWcagAaText(p.diePipColor, p.dieFaceBackground, "$prefix diePip/dieFace")
            assertWcagAaText(p.onPrimaryActionText, p.primaryActionColor, "$prefix onPrimaryAction/primaryAction")
            assertWcagAaText(p.onSecondaryActionText, p.secondaryActionColor, "$prefix onSecondaryAction/secondaryAction")

            // 2. Non-text graphics contrast (>= 3.0:1):
            // Pawn outline vs track tiles, star tile, and yard card/sockets
            assertNonTextContrast(p.pawnOutlineColor, p.trackTilePrimary, "$prefix pawnOutline/trackPrimary")
            assertNonTextContrast(p.pawnOutlineColor, p.trackTileAlternate, "$prefix pawnOutline/trackAlt")
            assertNonTextContrast(p.pawnOutlineColor, p.starTileBackground, "$prefix pawnOutline/starTile")
            assertNonTextContrast(p.pawnOutlineColor, p.yardCardBackground, "$prefix pawnOutline/yardCard")
            assertNonTextContrast(p.pawnOutlineColor, p.yardSocketFill, "$prefix pawnOutline/yardSocket")

            // Star emblem vs star tile background
            assertNonTextContrast(p.starIconColor, p.starTileBackground, "$prefix starIcon/starTile")

            // Text on themed gradient/water backdrops (>= 4.5:1 WCAG AA)
            assertWcagAaText(p.onBackdropTextPrimary, p.backdropColor, "$prefix onBackdropPrimary/top")
            assertWcagAaText(p.onBackdropTextPrimary, p.backdropBottomColor, "$prefix onBackdropPrimary/bottom")
            assertWcagAaText(p.onBackdropTextSecondary, p.backdropColor, "$prefix onBackdropSecondary/top")
            assertWcagAaText(p.onBackdropTextSecondary, p.backdropBottomColor, "$prefix onBackdropSecondary/bottom")

            // 3. Themed Switch contrast across checked, unchecked, and disabled states (>= 3.0:1)
            val sp = BoardThemePalette.switchPaletteFor(theme)
            assertNonTextContrast(sp.checkedThumbColor, sp.checkedTrackColor, "$prefix switch checkedThumb/track")
            assertNonTextContrast(sp.checkedTrackColor, p.hudSurfaceColor, "$prefix switch checkedTrack/surface")
            assertNonTextContrast(sp.uncheckedThumbColor, sp.uncheckedTrackColor, "$prefix switch uncheckedThumb/track")
            assertNonTextContrast(sp.uncheckedBorderColor, p.hudSurfaceColor, "$prefix switch uncheckedBorder/surface")
            assertNonTextContrast(sp.disabledCheckedThumbColor, sp.disabledCheckedTrackColor, "$prefix switch disabledCheckedThumb/track")
            assertNonTextContrast(sp.disabledCheckedTrackColor, p.hudSurfaceColor, "$prefix switch disabledCheckedTrack/surface")
            assertNonTextContrast(sp.disabledUncheckedThumbColor, sp.disabledUncheckedTrackColor, "$prefix switch disabledUncheckedThumb/track")
            assertNonTextContrast(sp.disabledUncheckedBorderColor, p.hudSurfaceColor, "$prefix switch disabledUncheckedBorder/surface")

            // Token marker on token fill (>= 3.0:1)
            for (ludoColor in LudoColor.entries) {
                assertNonTextContrast(
                    ludoColor.onFillColor,
                    ludoColor.fillColor,
                    "$prefix ${ludoColor.name} marker/fill",
                )
                val banner = BoardThemePalette.activeTurnBannerColors(ludoColor, theme)
                assertWcagAaText(
                    banner.contentColor,
                    banner.backgroundColor,
                    "$prefix ${ludoColor.name} activeTurnBanner text/bg",
                )
                assertWcagAaText(
                    banner.turnPillTextColor,
                    banner.turnPillBackgroundColor,
                    "$prefix ${ludoColor.name} activeTurnBanner pillText/pillBg",
                )
            }
        }
    }

    @Test
    fun inYardHudFallback_triggersOnCompactBoardsAndAllowsStandardPhones() {
        val density = 3f
        val standardPhoneBoard = FourArmBoardGeometry(boardSizePx = 336f * density)
        assertTrue(
            "336 dp board must fit in-yard HUD cleanly",
            canUseInYardHud(standardPhoneBoard, density),
        )

        val compactBoard = FourArmBoardGeometry(boardSizePx = 260f * density)
        assertFalse(
            "Compact 260 dp board must fall back to external dice tray",
            canUseInYardHud(compactBoard, density),
        )
    }
}
