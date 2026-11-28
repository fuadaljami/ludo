package ludo.app.ui.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FourArmBoardGeometryTest {

    private val boardSizePx = 1500f
    private val geometry = FourArmBoardGeometry(boardSizePx)
    private val cell = boardSizePx / 15f

    private fun assertCellCenter(actual: androidx.compose.ui.geometry.Offset, col: Int, row: Int) {
        assertEquals((col + 0.5f) * cell, actual.x, 0.01f)
        assertEquals((row + 0.5f) * cell, actual.y, 0.01f)
    }

    private fun assertInBoardBounds(pt: androidx.compose.ui.geometry.Offset) {
        assertTrue("x=${pt.x} out of [0, $boardSizePx]", pt.x in 0f..boardSizePx)
        assertTrue("y=${pt.y} out of [0, $boardSizePx]", pt.y in 0f..boardSizePx)
    }

    @Test
    fun all52LoopCoordinatesMatchBoardDocAndBounds() {
        // Exact mapping from docs/BOARD.md Section 3.1
        val expected = listOf(
            6 to 13, 6 to 12, 6 to 11, 6 to 10, 6 to 9,
            5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8, 0 to 7, 0 to 6,
            1 to 6, 2 to 6, 3 to 6, 4 to 6, 5 to 6,
            6 to 5, 6 to 4, 6 to 3, 6 to 2, 6 to 1, 6 to 0, 7 to 0, 8 to 0,
            8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5,
            9 to 6, 10 to 6, 11 to 6, 12 to 6, 13 to 6, 14 to 6, 14 to 7, 14 to 8,
            13 to 8, 12 to 8, 11 to 8, 10 to 8, 9 to 8,
            8 to 9, 8 to 10, 8 to 11, 8 to 12, 8 to 13, 8 to 14, 7 to 14, 6 to 14,
        )
        assertEquals(52, expected.size)

        val seenCells = HashSet<Pair<Int, Int>>()
        for (absIndex in 0 until 52) {
            val (col, row) = expected[absIndex]
            assertTrue("Duplicate loop cell ($col, $row)", seenCells.add(col to row))

            val center = geometry.loopSquareCenter(absIndex)
            assertInBoardBounds(center)
            assertCellCenter(center, col, row)

            val quad = geometry.loopSquareQuad(absIndex)
            assertEquals(4, quad.size)
            quad.forEach(::assertInBoardBounds)
        }
    }

    @Test
    fun allHomeColumnsMatchBoardDocAndBounds() {
        // Exact mapping from docs/BOARD.md Section 3.2
        val expectedHome = listOf(
            listOf(7 to 13, 7 to 12, 7 to 11, 7 to 10, 7 to 9), // Arm 0
            listOf(1 to 7, 2 to 7, 3 to 7, 4 to 7, 5 to 7),     // Arm 1
            listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 7 to 5),     // Arm 2
            listOf(13 to 7, 12 to 7, 11 to 7, 10 to 7, 9 to 7), // Arm 3
        )
        for (arm in 0..3) {
            for (homeIndex in 0..4) {
                val (col, row) = expectedHome[arm][homeIndex]
                val center = geometry.homeSquareCenter(arm, homeIndex)
                assertInBoardBounds(center)
                assertCellCenter(center, col, row)

                val quad = geometry.homeSquareQuad(arm, homeIndex)
                assertEquals(4, quad.size)
                quad.forEach(::assertInBoardBounds)

                // tokenCenter for steps 52..56 agrees with homeSquareCenter
                assertEquals(center, geometry.tokenCenter(arm, slot = 0, steps = 52 + homeIndex))
            }
        }
    }

    @Test
    fun allYardSlotsMatchRowLayout_stayInsideYardBounds_andSeparateFromHud() {
        val slotRowY = FourArmBoardGeometry.YARD_SLOT_ROW_OFFSET_Y
        val expectedSlots = listOf(
            listOf(1.25f to (9f + slotRowY), 2.42f to (9f + slotRowY), 3.58f to (9f + slotRowY), 4.75f to (9f + slotRowY)),
            listOf(1.25f to (0f + slotRowY), 2.42f to (0f + slotRowY), 3.58f to (0f + slotRowY), 4.75f to (0f + slotRowY)),
            listOf(10.25f to (0f + slotRowY), 11.42f to (0f + slotRowY), 12.58f to (0f + slotRowY), 13.75f to (0f + slotRowY)),
            listOf(10.25f to (9f + slotRowY), 11.42f to (9f + slotRowY), 12.58f to (9f + slotRowY), 13.75f to (9f + slotRowY)),
        )
        val yardRanges = listOf(
            (0f..6f * cell) to (9f * cell..15f * cell),
            (0f..6f * cell) to (0f..6f * cell),
            (9f * cell..15f * cell) to (0f..6f * cell),
            (9f * cell..15f * cell) to (9f * cell..15f * cell),
        )
        val socketRadius = geometry.tokenRadiusPx * 1.15f

        for (arm in 0..3) {
            val (xRange, yRange) = yardRanges[arm]
            val innerQuad = geometry.yardInnerQuad(arm)
            val innerLeft = innerQuad.minOf { it.x }
            val innerRight = innerQuad.maxOf { it.x }
            val innerTop = innerQuad.minOf { it.y }
            val innerBottom = innerQuad.maxOf { it.y }
            val hudRect = geometry.yardHudBounds(arm)

            val slotCenters = (0..3).map { slot ->
                val (gx, gy) = expectedSlots[arm][slot]
                val center = geometry.yardSlotCenter(arm, slot)
                assertInBoardBounds(center)
                assertEquals(gx * cell, center.x, 0.01f)
                assertEquals(gy * cell, center.y, 0.01f)
                assertTrue("Yard slot x out of yard bounds", center.x in xRange)
                assertTrue("Yard slot y out of yard bounds", center.y in yRange)
                assertTrue("Slot socket left edge out of inner box", center.x - socketRadius >= innerLeft)
                assertTrue("Slot socket right edge out of inner box", center.x + socketRadius <= innerRight)
                assertTrue("Slot socket top edge overlaps HUD box", center.y - socketRadius > hudRect.bottom)
                // Standing pawn head top = center.y - (0.44 + 0.68) * tokenRadiusPx
                val standingHeadTop = center.y - 1.12f * geometry.tokenRadiusPx
                assertTrue("Standing pawn head top must stay below HUD box", standingHeadTop > hudRect.bottom)
                assertTrue("Slot socket bottom edge out of inner box", center.y + socketRadius <= innerBottom)
                assertTrue("HUD box must sit inside inner yard", hudRect.top >= innerTop && hudRect.left >= innerLeft)
                assertEquals(center, geometry.tokenCenter(arm, slot, steps = 0))
                center
            }
            for (i in 0 until 3) {
                assertTrue(
                    "Adjacent yard sockets must not overlap",
                    slotCenters[i + 1].x - slotCenters[i].x > socketRadius * 2f,
                )
            }
        }
    }

    @Test
    fun finishCentersMatchBoardDocAndCenterRegion() {
        val expectedFinish = listOf(
            7.5f to 8.33f,
            6.67f to 7.5f,
            7.5f to 6.67f,
            8.33f to 7.5f,
        )
        val centerMin = 6f * cell
        val centerMax = 9f * cell
        for (arm in 0..3) {
            val (gx, gy) = expectedFinish[arm]
            val center = geometry.finishCenter(arm)
            assertEquals(gx * cell, center.x, 0.01f)
            assertEquals(gy * cell, center.y, 0.01f)
            assertTrue(center.x in centerMin..centerMax)
            assertTrue(center.y in centerMin..centerMax)
            assertEquals(center, geometry.tokenCenter(arm, slot = 2, steps = 57))
            assertEquals(3, geometry.finishTriangle(arm).size)
        }
    }

    @Test(expected = UnsupportedOperationException::class)
    fun createBoardGeometry_fiveArmsDeferredToM6() {
        createBoardGeometry(arms = 5, boardSizePx = 1000f)
    }
}
