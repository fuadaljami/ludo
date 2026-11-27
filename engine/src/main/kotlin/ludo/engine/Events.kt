package ludo.engine

/** Reason a seat earned a bonus roll. */
enum class BonusReason {
    SIX,
    CAPTURE,
    FINISH,
}

/** Reason a seat's turn was forfeited. */
enum class ForfeitReason {
    THREE_SIXES,
}

/**
 * Immutable events emitted by [LudoEngine] describing every state transition.
 * Replaying token-mutating events reproduces the resulting token array.
 */
sealed interface GameEvent {
    data class DiceRolled(val seat: Int, val value: Int) : GameEvent
    data class TokenLeftYard(val token: Int) : GameEvent
    data class TokenMoved(val token: Int, val fromSteps: Int, val toSteps: Int) : GameEvent
    data class TokenCaptured(val victim: Int, val by: Int, val absSquare: Int) : GameEvent
    data class TokenFinished(val token: Int) : GameEvent
    data class BonusRoll(val seat: Int, val reason: BonusReason) : GameEvent
    data class NoLegalMove(val seat: Int) : GameEvent
    data class TurnForfeited(val seat: Int, val reason: ForfeitReason) : GameEvent
    data class TurnPassed(val toSeat: Int) : GameEvent
    data class SeatFinished(val seat: Int, val rank: Int) : GameEvent
    data class GameOver(val winnerSeat: Int) : GameEvent
}
