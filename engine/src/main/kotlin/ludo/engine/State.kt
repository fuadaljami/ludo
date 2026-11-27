package ludo.engine

/** Current phase of the turn state machine. */
enum class GamePhase {
    AwaitingRoll,
    AwaitingMove,
    GameOver,
}

/**
 * Immutable view of the engine state exposed to the UI and bots.
 */
data class GameSnapshot(
    val board: BoardSpec,
    val seatArms: List<Int>,
    val rules: RulesConfig,
    val tokenSteps: List<Int>,
    val currentSeat: Int,
    val phase: GamePhase,
    val pendingRoll: Int?,
    val consecutiveSixes: Int,
    val attemptsLeft: Int,
    val finishedSeats: List<Int>,
    val perSeatFinishedCounts: List<Int>,
    val legalMoves: List<Move>,
)

/**
 * Plain-data save state containing only primitives, arrays, and [RulesConfig].
 * Serialization is handled outside `:engine`.
 */
data class SaveState(
    val arms: Int,
    val seatArms: IntArray,
    val rules: RulesConfig,
    val tokenSteps: IntArray,
    val currentSeat: Int,
    val phase: GamePhase,
    val pendingRoll: Int?,
    val consecutiveSixes: Int,
    val attemptsLeft: Int,
    val finishedSeats: IntArray,
    val diceState: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SaveState) return false
        return arms == other.arms &&
            seatArms.contentEquals(other.seatArms) &&
            rules == other.rules &&
            tokenSteps.contentEquals(other.tokenSteps) &&
            currentSeat == other.currentSeat &&
            phase == other.phase &&
            pendingRoll == other.pendingRoll &&
            consecutiveSixes == other.consecutiveSixes &&
            attemptsLeft == other.attemptsLeft &&
            finishedSeats.contentEquals(other.finishedSeats) &&
            diceState == other.diceState
    }

    override fun hashCode(): Int {
        var result = arms
        result = 31 * result + seatArms.contentHashCode()
        result = 31 * result + rules.hashCode()
        result = 31 * result + tokenSteps.contentHashCode()
        result = 31 * result + currentSeat
        result = 31 * result + phase.hashCode()
        result = 31 * result + (pendingRoll ?: 0)
        result = 31 * result + consecutiveSixes
        result = 31 * result + attemptsLeft
        result = 31 * result + finishedSeats.contentHashCode()
        result = 31 * result + diceState.hashCode()
        return result
    }
}
