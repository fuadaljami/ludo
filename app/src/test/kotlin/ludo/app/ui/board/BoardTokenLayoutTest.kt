package ludo.app.ui.board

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
}
