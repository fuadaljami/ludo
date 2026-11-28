package ludo.app.ui.board

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTokenLayoutTest {

    private val geometry = FourArmBoardGeometry(1500f)

    @Test
    fun tokensSharingSquare_haveDistinctOffsetCenters() {
        // Two seat-0 tokens at steps=1 (abs=0) and one seat-1 token at steps=40 (abs=(13+40-1)%52 = 0)
        val steps = listOf(
            1, 1, 0, 0, // seat 0 (arm 0)
            40, 0, 0, 0, // seat 1 (arm 1) -> abs 0 (safe start)
        )
        val rendered = computeRenderedTokens(
            geometry = geometry,
            seatArms = listOf(0, 2), // wait: seat 1 on arm 2: (26+27-1)%52=0
            displayedTokenSteps = listOf(
                1, 1, 0, 0,
                27, 0, 0, 0,
            ),
            legalTokens = setOf(0, 1),
        )
        val shared = rendered.filter { it.token in listOf(0, 1, 4) }
        assertEquals(3, shared.size)
        val centers = shared.map { it.centerPx }.toSet()
        assertEquals("All 3 tokens sharing abs=0 must have distinct centers", 3, centers.size)
        // Smaller radius when sharing a square
        assertTrue(shared.all { it.radiusPx < geometry.tokenRadiusPx })
    }

    @Test
    fun activeHoppingToken_interpolatesBetweenFromAndToWithArcLift() {
        val steps = listOf(1, 0, 0, 0, 0, 0, 0, 0)
        val hop = TokenHopAnimation(token = 0, fromSteps = 1, toSteps = 2, progress = 0.5f)
        val rendered = computeRenderedTokens(
            geometry = geometry,
            seatArms = listOf(0, 2),
            displayedTokenSteps = steps,
            legalTokens = emptySet(),
            activeHop = hop,
        )
        val hopping = rendered.first { it.token == 0 }
        val from = geometry.tokenCenter(arm = 0, slot = 0, steps = 1)
        val to = geometry.tokenCenter(arm = 0, slot = 0, steps = 2)
        assertEquals((from.x + to.x) / 2f, hopping.centerPx.x, 0.01f)
        // Lifted upward (smaller y) due to hop arc
        assertTrue(hopping.centerPx.y < (from.y + to.y) / 2f)
    }

    @Test
    fun fourStackedTokens_keepNonOverlappingHeads_andDrawOrderSortsByYWithHopOnTop() {
        val steps = listOf(1, 1, 1, 1, 2, 0, 0, 0)
        val rendered = computeRenderedTokens(
            geometry = geometry,
            seatArms = listOf(0, 2),
            displayedTokenSteps = steps,
            legalTokens = setOf(0, 4),
        )
        val stacked = rendered.filter { it.token in 0..3 }
        assertEquals(4, stacked.size)
        val headDiameter = stacked[0].radiusPx * 0.68f * 2f
        for (i in stacked.indices) {
            for (j in i + 1 until stacked.size) {
                val dist = hypot(
                    stacked[i].centerPx.x - stacked[j].centerPx.x,
                    stacked[i].centerPx.y - stacked[j].centerPx.y,
                )
                assertTrue(
                    "Stacked pawn heads $i and $j too close: $dist < $headDiameter",
                    dist >= headDiameter,
                )
            }
        }

        // Token 4 is at steps=2 (row 12, smaller y) and token 0..3 are at steps=1 (row 13, larger y).
        // When token 4 is NOT hopping, row 12 draws before row 13; when token 4 IS hopping, it draws last.
        val staticOrder = sortTokensForDrawing(rendered, activeHopToken = null).map { it.token }
        val row12Idx = staticOrder.indexOf(4)
        val row13MinIdx = (0..3).minOf { staticOrder.indexOf(it) }
        assertTrue("Upper row must draw before lower row", row12Idx < row13MinIdx)

        val hopOrder = sortTokensForDrawing(rendered, activeHopToken = 4).map { it.token }
        assertEquals("Active hopping token must draw last on top", 4, hopOrder.last())
    }
}
