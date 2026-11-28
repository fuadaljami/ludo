package ludo.app.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import ludo.engine.BoardSpec

/**
 * 4-arm (`15 x 15` grid) [BoardGeometry] matching `docs/BOARD.md` Section 3.
 */
class FourArmBoardGeometry(
    override val boardSizePx: Float,
) : BoardGeometry {
    init {
        require(boardSizePx > 0f) { "boardSizePx must be > 0, got $boardSizePx" }
    }

    override val board: BoardSpec = BoardSpec(4)
    override val cellSizePx: Float = boardSizePx / GRID_SIZE
    override val tokenRadiusPx: Float = cellSizePx * 0.36f

    override fun loopSquareCenter(absIndex: Int): Offset {
        require(absIndex in 0 until board.loop) { "Loop index $absIndex out of range 0 until ${board.loop}" }
        val (col, row) = LOOP_CELLS[absIndex]
        return Offset((col + 0.5f) * cellSizePx, (row + 0.5f) * cellSizePx)
    }

    override fun loopSquareQuad(absIndex: Int): List<Offset> {
        require(absIndex in 0 until board.loop) { "Loop index $absIndex out of range 0 until ${board.loop}" }
        val (col, row) = LOOP_CELLS[absIndex]
        return cellQuad(col.toFloat(), row.toFloat(), 1f, 1f)
    }

    override fun homeSquareCenter(arm: Int, homeIndex: Int): Offset {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0..3" }
        require(homeIndex in 0..4) { "homeIndex $homeIndex out of range 0..4" }
        val (col, row) = HOME_CELLS[arm][homeIndex]
        return Offset((col + 0.5f) * cellSizePx, (row + 0.5f) * cellSizePx)
    }

    override fun homeSquareQuad(arm: Int, homeIndex: Int): List<Offset> {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0..3" }
        require(homeIndex in 0..4) { "homeIndex $homeIndex out of range 0..4" }
        val (col, row) = HOME_CELLS[arm][homeIndex]
        return cellQuad(col.toFloat(), row.toFloat(), 1f, 1f)
    }

    override fun yardSlotCenter(arm: Int, slot: Int): Offset {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0..3" }
        require(slot in 0..3) { "slot $slot out of range 0..3" }
        val (gx, gy) = YARD_SLOTS[arm][slot]
        return Offset(gx * cellSizePx, gy * cellSizePx)
    }

    override fun yardQuad(arm: Int): List<Offset> {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0..3" }
        val (x0, y0) = YARD_ORIGINS[arm]
        return cellQuad(x0.toFloat(), y0.toFloat(), 6f, 6f)
    }

    override fun yardInnerQuad(arm: Int): List<Offset> {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0..3" }
        val (x0, y0) = YARD_ORIGINS[arm]
        return cellQuad(x0 + YARD_INNER_INSET, y0 + YARD_INNER_INSET, YARD_INNER_SIZE, YARD_INNER_SIZE)
    }

    override fun yardHudBounds(arm: Int): Rect {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0..3" }
        val (x0, y0) = YARD_ORIGINS[arm]
        val left = (x0 + YARD_INNER_INSET) * cellSizePx
        val top = (y0 + YARD_INNER_INSET) * cellSizePx
        val right = (x0 + YARD_INNER_INSET + YARD_INNER_SIZE) * cellSizePx
        val bottom = (y0 + YARD_HUD_BOTTOM) * cellSizePx
        return Rect(left = left, top = top, right = right, bottom = bottom)
    }

    override fun finishCenter(arm: Int): Offset {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0..3" }
        val (gx, gy) = FINISH_CENTERS[arm]
        return Offset(gx * cellSizePx, gy * cellSizePx)
    }

    override fun finishTriangle(arm: Int): List<Offset> {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0..3" }
        return FINISH_TRIANGLES[arm].map { (gx, gy) -> Offset(gx * cellSizePx, gy * cellSizePx) }
    }

    override fun centerPolygon(): List<Offset> = listOf(
        Offset(6f * cellSizePx, 6f * cellSizePx),
        Offset(9f * cellSizePx, 6f * cellSizePx),
        Offset(9f * cellSizePx, 9f * cellSizePx),
        Offset(6f * cellSizePx, 9f * cellSizePx),
    )

    private fun cellQuad(x: Float, y: Float, width: Float, height: Float): List<Offset> = listOf(
        Offset(x * cellSizePx, y * cellSizePx),
        Offset((x + width) * cellSizePx, y * cellSizePx),
        Offset((x + width) * cellSizePx, (y + height) * cellSizePx),
        Offset(x * cellSizePx, (y + height) * cellSizePx),
    )

    companion object {
        const val GRID_SIZE = 15f
        const val YARD_INNER_INSET = 0.45f
        const val YARD_INNER_SIZE = 5.10f
        const val YARD_HUD_BOTTOM = 3.55f
        const val YARD_SLOT_ROW_OFFSET_Y = 4.48f

        private data class GridCell(val col: Int, val row: Int)
        private data class GridPoint(val x: Float, val y: Float)

        /** Exact `0..51` loop table from `docs/BOARD.md` Section 3.1. */
        private val LOOP_CELLS: List<GridCell> = listOf(
            // 0..4: Arm 0 start & inward
            GridCell(6, 13), GridCell(6, 12), GridCell(6, 11), GridCell(6, 10), GridCell(6, 9),
            // 5..12: Arm 1 outward, star (8), home mouth (11), corner (12)
            GridCell(5, 8), GridCell(4, 8), GridCell(3, 8), GridCell(2, 8), GridCell(1, 8),
            GridCell(0, 8), GridCell(0, 7), GridCell(0, 6),
            // 13..17: Arm 1 start & inward
            GridCell(1, 6), GridCell(2, 6), GridCell(3, 6), GridCell(4, 6), GridCell(5, 6),
            // 18..25: Arm 2 outward, star (21), home mouth (24), corner (25)
            GridCell(6, 5), GridCell(6, 4), GridCell(6, 3), GridCell(6, 2), GridCell(6, 1),
            GridCell(6, 0), GridCell(7, 0), GridCell(8, 0),
            // 26..30: Arm 2 start & inward
            GridCell(8, 1), GridCell(8, 2), GridCell(8, 3), GridCell(8, 4), GridCell(8, 5),
            // 31..38: Arm 3 outward, star (34), home mouth (37), corner (38)
            GridCell(9, 6), GridCell(10, 6), GridCell(11, 6), GridCell(12, 6), GridCell(13, 6),
            GridCell(14, 6), GridCell(14, 7), GridCell(14, 8),
            // 39..43: Arm 3 start & inward
            GridCell(13, 8), GridCell(12, 8), GridCell(11, 8), GridCell(10, 8), GridCell(9, 8),
            // 44..51: Arm 0 outward, star (47), home mouth (50), corner (51)
            GridCell(8, 9), GridCell(8, 10), GridCell(8, 11), GridCell(8, 12), GridCell(8, 13),
            GridCell(8, 14), GridCell(7, 14), GridCell(6, 14),
        )

        /** Exact home-column cells (`steps 52..56`) from `docs/BOARD.md` Section 3.2. */
        private val HOME_CELLS: List<List<GridCell>> = listOf(
            // Arm 0 (Bottom)
            listOf(GridCell(7, 13), GridCell(7, 12), GridCell(7, 11), GridCell(7, 10), GridCell(7, 9)),
            // Arm 1 (Left)
            listOf(GridCell(1, 7), GridCell(2, 7), GridCell(3, 7), GridCell(4, 7), GridCell(5, 7)),
            // Arm 2 (Top)
            listOf(GridCell(7, 1), GridCell(7, 2), GridCell(7, 3), GridCell(7, 4), GridCell(7, 5)),
            // Arm 3 (Right)
            listOf(GridCell(13, 7), GridCell(12, 7), GridCell(11, 7), GridCell(10, 7), GridCell(9, 7)),
        )

        /** Top-left cell `(col, row)` of each 6x6 yard block from `docs/BOARD.md` Section 3.3. */
        private val YARD_ORIGINS: List<GridCell> = listOf(
            GridCell(0, 9), // Arm 0: Bottom-Left
            GridCell(0, 0), // Arm 1: Top-Left
            GridCell(9, 0), // Arm 2: Top-Right
            GridCell(9, 9), // Arm 3: Bottom-Right
        )

        /**
         * Horizontal row yard slot centers leaving top [YARD_HUD_BOTTOM] clear for the in-yard
         * player badge & >= 48 dp die (with non-overlapping sockets inside `yardInnerQuad`).
         */
        private val YARD_SLOTS: List<List<GridPoint>> = YARD_ORIGINS.map { (x0, y0) ->
            listOf(
                GridPoint(x0 + 1.25f, y0 + YARD_SLOT_ROW_OFFSET_Y),
                GridPoint(x0 + 2.42f, y0 + YARD_SLOT_ROW_OFFSET_Y),
                GridPoint(x0 + 3.58f, y0 + YARD_SLOT_ROW_OFFSET_Y),
                GridPoint(x0 + 4.75f, y0 + YARD_SLOT_ROW_OFFSET_Y),
            )
        }

        /** Exact finish triangle centers from `docs/BOARD.md` Section 3.2. */
        private val FINISH_CENTERS: List<GridPoint> = listOf(
            GridPoint(7.5f, 8.33f), // Arm 0 (Bottom)
            GridPoint(6.67f, 7.5f), // Arm 1 (Left)
            GridPoint(7.5f, 6.67f), // Arm 2 (Top)
            GridPoint(8.33f, 7.5f), // Arm 3 (Right)
        )

        private val FINISH_TRIANGLES: List<List<GridPoint>> = listOf(
            // Arm 0 (Bottom)
            listOf(GridPoint(6f, 9f), GridPoint(9f, 9f), GridPoint(7.5f, 7.5f)),
            // Arm 1 (Left)
            listOf(GridPoint(6f, 6f), GridPoint(6f, 9f), GridPoint(7.5f, 7.5f)),
            // Arm 2 (Top)
            listOf(GridPoint(6f, 6f), GridPoint(9f, 6f), GridPoint(7.5f, 7.5f)),
            // Arm 3 (Right)
            listOf(GridPoint(9f, 6f), GridPoint(9f, 9f), GridPoint(7.5f, 7.5f)),
        )
    }
}
