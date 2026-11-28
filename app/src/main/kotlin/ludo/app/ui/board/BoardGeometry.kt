package ludo.app.ui.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import ludo.engine.BoardSpec

/**
 * Geometry abstraction mapping logical Ludo board positions onto 2D canvas coordinates.
 *
 * Designed so the 4-arm board (M3/M5) and 5-arm board (M6) share a single Canvas renderer
 * and tap-resolution pipeline.
 */
interface BoardGeometry {
    val board: BoardSpec
    val boardSizePx: Float
    val cellSizePx: Float
    val tokenRadiusPx: Float

    /** Center of main-loop square [absIndex] in `0 until board.loop`. */
    fun loopSquareCenter(absIndex: Int): Offset

    /** Clockwise 4-vertex quad of main-loop square [absIndex] in `0 until board.loop`. */
    fun loopSquareQuad(absIndex: Int): List<Offset>

    /** Center of home-column square [homeIndex] (`0..4`, i.e., `board.homeFirst + homeIndex`) for [arm]. */
    fun homeSquareCenter(arm: Int, homeIndex: Int): Offset

    /** Clockwise 4-vertex quad of home-column square [homeIndex] (`0..4`) for [arm]. */
    fun homeSquareQuad(arm: Int, homeIndex: Int): List<Offset>

    /** Center of yard slot [slot] (`0..3`) for [arm]. */
    fun yardSlotCenter(arm: Int, slot: Int): Offset

    /** Clockwise 4-vertex outer quad of the yard for [arm]. */
    fun yardQuad(arm: Int): List<Offset>

    /** Clockwise 4-vertex inner card box quad of the yard for [arm]. */
    fun yardInnerQuad(arm: Int): List<Offset>

    /**
     * Optional rectangle inside [arm]'s yard reserved for the in-yard player HUD and pipped die.
     * Returns `null` when the geometry does not use an in-yard HUD (e.g. M6 5-arm board),
     * triggering the compact external dice tray fallback.
     */
    fun yardHudBounds(arm: Int): Rect? = null

    /** Center of the finish triangle for [arm]. */
    fun finishCenter(arm: Int): Offset

    /** Triangle vertices (3 points) of the finish wedge for [arm]. */
    fun finishTriangle(arm: Int): List<Offset>

    /** Vertices of the central finish polygon (`4` for cross board, `5` for pentagon board). */
    fun centerPolygon(): List<Offset>

    /** Maps a token belonging to [arm] at [slot] (`0..3`) and [steps] (`0..board.finish`) to its base center. */
    fun tokenCenter(arm: Int, slot: Int, steps: Int): Offset {
        require(arm in 0 until board.arms) { "Arm $arm out of range 0 until ${board.arms}" }
        require(slot in 0..3) { "Slot $slot out of range 0..3" }
        return when {
            steps == 0 -> yardSlotCenter(arm, slot)
            steps in 1..board.mainLast -> loopSquareCenter(board.absIndex(board.start(arm), steps))
            steps in board.homeFirst..board.homeLast -> homeSquareCenter(arm, steps - board.homeFirst)
            steps == board.finish -> finishCenter(arm)
            else -> throw IllegalArgumentException("Steps $steps out of range 0..${board.finish}")
        }
    }
}

/**
 * Creates a [BoardGeometry] for [arms] sized to fit inside a square of [boardSizePx] pixels.
 */
fun createBoardGeometry(arms: Int, boardSizePx: Float): BoardGeometry {
    require(boardSizePx > 0f) { "boardSizePx must be > 0, got $boardSizePx" }
    return when (arms) {
        4 -> FourArmBoardGeometry(boardSizePx)
        5 -> throw UnsupportedOperationException("5-arm board geometry is scheduled for M6")
        else -> throw IllegalArgumentException("Unsupported arm count: $arms")
    }
}
