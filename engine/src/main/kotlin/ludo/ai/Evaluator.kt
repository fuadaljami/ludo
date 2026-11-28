package ludo.ai

import ludo.engine.BoardSpec
import ludo.engine.GameSnapshot
import ludo.engine.LudoEngine
import ludo.engine.Move

/**
 * Shared pure position evaluator, exact 1-roll danger model, 1-ply capture move bonus,
 * and move deduplication helpers (Sections 8.2 & 8.3).
 */
object Evaluator {

    private const val DIE_FACES = 6.0

    /**
     * Pure evaluation of [state] from [seat]'s viewpoint (Section 8.2).
     *
     * When [includeSafetyAndRisk] is `false` (Easy tier), safe squares, home-column protection,
     * and 1-roll capture risk are omitted.
     */
    fun evaluate(
        state: GameSnapshot,
        seat: Int,
        weights: AiWeights = AiWeights.DEFAULT,
        includeSafetyAndRisk: Boolean = true,
    ): Double {
        val board = state.board
        val seatCount = state.seatArms.size
        require(seat in 0 until seatCount) { "Seat $seat out of range 0 until $seatCount" }
        return evaluateCore(
            board = board,
            seatCount = seatCount,
            seatStartOf = { s -> board.start(state.seatArms[s]) },
            stepsOf = { t -> state.tokenSteps[t] },
            seat = seat,
            weights = weights,
            includeSafetyAndRisk = includeSafetyAndRisk,
        )
    }

    /**
     * Exact 1-roll probability `P_hit` that at least one opponent token can legally capture a token
     * of [seat] sitting on a non-safe loop square at [steps] (Section 8.3).
     *
     * Enumerates opponent rolls `1..6` explicitly, respecting safe squares, home columns, and
     * yard safety. Returns `0.0` if [steps] is not on an exposed non-safe loop square.
     */
    fun computeHitProbability(
        state: GameSnapshot,
        seat: Int,
        steps: Int,
    ): Double {
        val board = state.board
        val seatCount = state.seatArms.size
        require(seat in 0 until seatCount) { "Seat $seat out of range 0 until $seatCount" }
        if (steps !in 1..board.mainLast) return 0.0
        val absSq = board.absIndex(board.start(state.seatArms[seat]), steps)
        if (board.isSafe(absSq)) return 0.0
        return computeHitProbabilityCore(
            board = board,
            seatCount = seatCount,
            seatStartOf = { s -> board.start(state.seatArms[s]) },
            stepsOf = { t -> state.tokenSteps[t] },
            targetSeat = seat,
            absSq = absSq,
        )
    }

    /**
     * Flat 1-ply capture bonus for Easy and Medium (Section 8.2 & 8.6):
     * `captureBonusBase + captureVictimStepWeight * sum(victimSteps)` when [move] captures
     * one or more opponent tokens on a non-safe loop square, or `0.0` otherwise.
     */
    fun moveBonus(
        state: GameSnapshot,
        move: Move,
        roll: Int,
        weights: AiWeights = AiWeights.DEFAULT,
    ): Double {
        val board = state.board
        val seat = state.currentSeat
        val fromSteps = state.tokenSteps[move.token]
        val toSteps = if (fromSteps == 0) 1 else minOf(fromSteps + roll, board.finish)
        if (toSteps !in 1..board.mainLast) return 0.0
        val absSq = board.absIndex(board.start(state.seatArms[seat]), toSteps)
        if (board.isSafe(absSq)) return 0.0

        var victimStepsSum = 0
        val seatCount = state.seatArms.size
        for (opp in 0 until seatCount) {
            if (opp == seat) continue
            val oppStart = board.start(state.seatArms[opp])
            val oppBase = opp * 4
            for (k in 0 until 4) {
                val oppSteps = state.tokenSteps[oppBase + k]
                if (oppSteps in 1..board.mainLast && board.absIndex(oppStart, oppSteps) == absSq) {
                    victimStepsSum += oppSteps
                }
            }
        }

        return if (victimStepsSum > 0) {
            weights.captureBonusBase + weights.captureVictimStepWeight * victimStepsSum
        } else {
            0.0
        }
    }

    /**
     * Deduplicates equivalent legal moves by `steps` (deterministic tie-break: lowest token ID).
     */
    fun deduplicateMovesBySteps(legal: List<Move>, tokenSteps: List<Int>): List<Move> {
        if (legal.size <= 1) return legal
        val sorted = legal.sortedBy { it.token }
        val result = ArrayList<Move>(sorted.size)
        for (i in sorted.indices) {
            val move = sorted[i]
            val steps = tokenSteps[move.token]
            var seen = false
            for (j in 0 until result.size) {
                if (tokenSteps[result[j].token] == steps) {
                    seen = true
                    break
                }
            }
            if (!seen) {
                result.add(move)
            }
        }
        return result
    }

    internal fun evaluateEngine(
        engine: LudoEngine,
        seat: Int,
        weights: AiWeights,
        includeSafetyAndRisk: Boolean = true,
    ): Double = evaluateCore(
        board = engine.board,
        seatCount = engine.seatCount,
        seatStartOf = { s -> engine.seatStart(s) },
        stepsOf = { t -> engine.stepsOf(t) },
        seat = seat,
        weights = weights,
        includeSafetyAndRisk = includeSafetyAndRisk,
    )

    internal fun evaluateHardLeaf(
        engine: LudoEngine,
        me: Int,
        weights: AiWeights,
    ): Double {
        val seatCount = engine.seatCount
        val myValue = evaluateEngine(engine, me, weights, includeSafetyAndRisk = true)
        var oppSum = 0.0
        for (s in 0 until seatCount) {
            if (s != me) {
                oppSum += evaluateEngine(engine, s, weights, includeSafetyAndRisk = true)
            }
        }
        val oppMean = oppSum / (seatCount - 1).toDouble()
        return myValue - weights.opponentWeight * oppMean
    }

    internal fun scoreOnePlyFromArrays(
        board: BoardSpec,
        seatCount: Int,
        seatStarts: IntArray,
        tokens: IntArray,
        scratchAfterTokens: IntArray,
        seat: Int,
        token: Int,
        roll: Int,
        weights: AiWeights,
        includeSafetyAndRisk: Boolean,
    ): Double {
        tokens.copyInto(scratchAfterTokens)
        val fromSteps = tokens[token]
        val toSteps = if (fromSteps == 0) 1 else minOf(fromSteps + roll, board.finish)
        scratchAfterTokens[token] = toSteps

        var victimStepsSum = 0
        if (toSteps in 1..board.mainLast) {
            val absSq = board.absIndex(seatStarts[seat], toSteps)
            if (!board.isSafe(absSq)) {
                for (opp in 0 until seatCount) {
                    if (opp == seat) continue
                    val oppStart = seatStarts[opp]
                    val oppBase = opp * 4
                    for (k in 0 until 4) {
                        val oppTok = oppBase + k
                        val oppSteps = tokens[oppTok]
                        if (oppSteps in 1..board.mainLast && board.absIndex(oppStart, oppSteps) == absSq) {
                            scratchAfterTokens[oppTok] = 0
                            victimStepsSum += oppSteps
                        }
                    }
                }
            }
        }

        val posScore = evaluateCore(
            board = board,
            seatCount = seatCount,
            seatStartOf = { s -> seatStarts[s] },
            stepsOf = { t -> scratchAfterTokens[t] },
            seat = seat,
            weights = weights,
            includeSafetyAndRisk = includeSafetyAndRisk,
        )
        val bonus = if (victimStepsSum > 0) {
            weights.captureBonusBase + weights.captureVictimStepWeight * victimStepsSum
        } else {
            0.0
        }
        return posScore + bonus
    }

    internal fun deduplicateTokensFromEngine(
        legal: List<Move>,
        engine: LudoEngine,
        outTokens: IntArray,
    ): Int {
        var count = 0
        for (i in legal.indices) {
            val tok = legal[i].token
            val steps = engine.stepsOf(tok)
            var matchedIndex = -1
            for (j in 0 until count) {
                if (engine.stepsOf(outTokens[j]) == steps) {
                    matchedIndex = j
                    break
                }
            }
            if (matchedIndex < 0) {
                outTokens[count++] = tok
            } else if (tok < outTokens[matchedIndex]) {
                outTokens[matchedIndex] = tok
            }
        }
        // Simple insertion sort (at most 4 items) so token order is deterministic ascending.
        for (i in 1 until count) {
            val key = outTokens[i]
            var j = i - 1
            while (j >= 0 && outTokens[j] > key) {
                outTokens[j + 1] = outTokens[j]
                j--
            }
            outTokens[j + 1] = key
        }
        return count
    }

    private inline fun evaluateCore(
        board: BoardSpec,
        seatCount: Int,
        crossinline seatStartOf: (Int) -> Int,
        crossinline stepsOf: (Int) -> Int,
        seat: Int,
        weights: AiWeights,
        includeSafetyAndRisk: Boolean,
    ): Double {
        val base = seat * 4
        val myStart = seatStartOf(seat)
        var score = 0.0

        for (k in 0 until 4) {
            val steps = stepsOf(base + k)
            if (steps == 0) continue

            score += weights.exit + steps * weights.progress
            if (steps == board.finish) {
                score += weights.finished
                continue
            }
            if (!includeSafetyAndRisk) continue

            if (steps >= board.homeFirst) {
                score += weights.homeColumn
            } else {
                val absSq = board.absIndex(myStart, steps)
                if (board.isSafe(absSq)) {
                    score += weights.safeSquare
                } else {
                    val pHit = computeHitProbabilityCore(
                        board = board,
                        seatCount = seatCount,
                        seatStartOf = seatStartOf,
                        stepsOf = stepsOf,
                        targetSeat = seat,
                        absSq = absSq,
                    )
                    score -= weights.riskWeight * pHit * (steps + weights.riskBaseOffset)
                }
            }
        }

        return score
    }

    private inline fun computeHitProbabilityCore(
        board: BoardSpec,
        seatCount: Int,
        crossinline seatStartOf: (Int) -> Int,
        crossinline stepsOf: (Int) -> Int,
        targetSeat: Int,
        absSq: Int,
    ): Double {
        var surviveProb = 1.0
        val mainLast = board.mainLast
        val loop = board.loop

        for (opp in 0 until seatCount) {
            if (opp == targetSeat) continue
            val oppStart = seatStartOf(opp)
            val oppBase = opp * 4
            var rollMask = 0

            for (k in 0 until 4) {
                val oppSteps = stepsOf(oppBase + k)
                if (oppSteps in 1..mainLast) {
                    val oppAbs = board.absIndex(oppStart, oppSteps)
                    for (r in 1..6) {
                        if (oppSteps + r <= mainLast && (oppAbs + r) % loop == absSq) {
                            rollMask = rollMask or (1 shl r)
                        }
                    }
                }
            }

            if (rollMask != 0) {
                val pOpp = rollMask.countOneBits().toDouble() / DIE_FACES
                surviveProb *= (1.0 - pOpp)
            }
        }

        return 1.0 - surviveProb
    }
}
