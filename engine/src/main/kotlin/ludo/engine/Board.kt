package ludo.engine

/**
 * Geometric and index specification for an N-arm Ludo board (N = 4 or 5).
 *
 * All loop indices are in `0 until loop`, increasing clockwise.
 */
data class BoardSpec(val arms: Int) {
    init {
        require(arms == 4 || arms == 5) { "Unsupported arm count: $arms" }
    }

    /** Total number of main-loop squares (`13 * arms`). */
    val loop: Int = 13 * arms

    /** Last step index on the main loop before turning into the home column (`loop - 1`). */
    val mainLast: Int = loop - 1

    /** First step index in a seat's home column (`loop`). */
    val homeFirst: Int = loop

    /** Last step index in a seat's home column (`loop + 4`). */
    val homeLast: Int = loop + 4

    /** Step index representing a finished token (`loop + 5`). */
    val finish: Int = loop + 5

    /** Absolute loop index of the start square for [arm]. */
    fun start(arm: Int): Int {
        require(arm in 0 until arms) { "Arm $arm out of range for $arms-arm board" }
        return 13 * arm
    }

    /** Absolute loop index of the star safe square for [arm]. */
    fun star(arm: Int): Int {
        require(arm in 0 until arms) { "Arm $arm out of range for $arms-arm board" }
        return 13 * arm + 8
    }

    /** Returns true if [absIndex] on the main loop is a safe square (any arm's start or star). */
    fun isSafe(absIndex: Int): Boolean {
        require(absIndex in 0 until loop) { "Absolute index $absIndex out of range 0 until $loop" }
        val mod = absIndex % 13
        return mod == 0 || mod == 8
    }

    /** Converts a seat's loop [steps] (`1..mainLast`) to an absolute loop index (`0 until loop`). */
    fun absIndex(seatStart: Int, steps: Int): Int {
        require(steps in 1..mainLast) { "Steps $steps is not on main loop (1..$mainLast)" }
        return (seatStart + steps - 1) % loop
    }
}

/** Identifies a legal token move by its flat token index (`seat * 4 + slot`). */
data class Move(val token: Int)

/**
 * Assigns [seats] seats evenly around an [arms]-arm board using exact integer half-up rounding:
 * `arm_i = (2 * i * arms + seats) / (2 * seats)`.
 */
fun defaultSeatArms(arms: Int, seats: Int): List<Int> {
    require(arms == 4 || arms == 5) { "Unsupported arm count: $arms" }
    require(seats in 2..arms) { "Seat count $seats must be in 2..$arms" }
    return List(seats) { i -> (2 * i * arms + seats) / (2 * seats) }
}
