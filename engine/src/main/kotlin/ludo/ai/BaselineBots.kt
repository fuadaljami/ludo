package ludo.ai

import ludo.engine.GameSnapshot
import ludo.engine.Move

/**
 * Baseline M2 bot that chooses uniformly at random among legal moves using its own [BotRng].
 */
class RandomBot(val rng: BotRng) : Bot {
    override fun chooseMove(view: GameSnapshot, roll: Int, legal: List<Move>): Move {
        require(legal.isNotEmpty()) { "Legal moves must not be empty" }
        if (legal.size == 1) return legal[0]
        return legal[rng.nextInt(legal.size)]
    }
}

/**
 * Baseline M2 heuristic bot prioritizing:
 * captures > finishes > exits > advances lead token.
 */
class GreedyBot : Bot {
    override fun chooseMove(view: GameSnapshot, roll: Int, legal: List<Move>): Move {
        require(legal.isNotEmpty()) { "Legal moves must not be empty" }
        if (legal.size == 1) return legal[0]

        val board = view.board
        val seat = view.currentSeat
        val seatStart = board.start(view.seatArms[seat])
        val seatCount = view.seatArms.size

        var bestMove = legal[0]
        var bestCategory = -1
        var bestCaptureVictimSteps = -1
        var bestFromSteps = -1

        for (move in legal) {
            val token = move.token
            val fromSteps = view.tokenSteps[token]
            val toSteps = if (fromSteps == 0) 1 else minOf(fromSteps + roll, board.finish)

            val captureVictimSteps = computeCapturedVictimSteps(
                view = view,
                movingSeat = seat,
                movingSeatStart = seatStart,
                seatCount = seatCount,
                toSteps = toSteps,
            )
            val isCapture = captureVictimSteps > 0
            val isFinish = toSteps == board.finish
            val isExit = fromSteps == 0

            val category = when {
                isCapture -> 3
                isFinish -> 2
                isExit -> 1
                else -> 0
            }

            val isBetter = when {
                category != bestCategory -> category > bestCategory
                captureVictimSteps != bestCaptureVictimSteps -> captureVictimSteps > bestCaptureVictimSteps
                fromSteps != bestFromSteps -> fromSteps > bestFromSteps
                else -> token < bestMove.token
            }

            if (isBetter) {
                bestMove = move
                bestCategory = category
                bestCaptureVictimSteps = captureVictimSteps
                bestFromSteps = fromSteps
            }
        }

        return bestMove
    }

    private fun computeCapturedVictimSteps(
        view: GameSnapshot,
        movingSeat: Int,
        movingSeatStart: Int,
        seatCount: Int,
        toSteps: Int,
    ): Int {
        val board = view.board
        if (toSteps !in 1..board.mainLast) return 0
        val absSq = board.absIndex(movingSeatStart, toSteps)
        if (board.isSafe(absSq)) return 0

        var victimStepsSum = 0
        for (otherSeat in 0 until seatCount) {
            if (otherSeat == movingSeat) continue
            val otherStart = board.start(view.seatArms[otherSeat])
            val base = otherSeat * 4
            for (k in 0 until 4) {
                val otherSteps = view.tokenSteps[base + k]
                if (otherSteps in 1..board.mainLast) {
                    if (board.absIndex(otherStart, otherSteps) == absSq) {
                        victimStepsSum += otherSteps
                    }
                }
            }
        }
        return victimStepsSum
    }
}
