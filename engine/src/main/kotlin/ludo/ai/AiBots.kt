package ludo.ai

import kotlin.math.exp
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import ludo.engine.BoardSpec
import ludo.engine.EndCondition
import ludo.engine.GameEvent
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.LudoEngine
import ludo.engine.Move
import ludo.engine.RulesConfig
import ludo.engine.ThreeSixesPolicy

/**
 * Factory creating an Easy, Medium, or Hard [Bot] sharing the unified evaluator.
 */
fun createBot(
    tier: AiTier,
    rng: BotRng,
    weights: AiWeights = AiWeights.DEFAULT,
    maxLeafNodes: Int = HardBot.DEFAULT_MAX_LEAF_NODES,
    timeLimitMs: Long = Long.MAX_VALUE,
): Bot = when (tier) {
    AiTier.EASY -> SoftmaxBot(
        includeSafetyAndRisk = false,
        temperature = weights.easyTemperature,
        rng = rng,
        weights = weights,
    )
    AiTier.MEDIUM -> SoftmaxBot(
        includeSafetyAndRisk = true,
        temperature = weights.mediumTemperature,
        rng = rng,
        weights = weights,
    )
    AiTier.HARD -> HardBot(
        weights = weights,
        maxLeafNodes = maxLeafNodes,
        timeLimitMs = timeLimitMs,
    )
}

/**
 * Unified 1-ply Softmax bot serving Easy (`includeSafetyAndRisk = false`) and
 * Medium (`includeSafetyAndRisk = true`) tiers (Section 8.4).
 */
class SoftmaxBot(
    val includeSafetyAndRisk: Boolean,
    val temperature: Double,
    val rng: BotRng,
    val weights: AiWeights = AiWeights.DEFAULT,
) : Bot {

    private var scratchSeatStarts = IntArray(0)
    private var scratchTokens = IntArray(0)
    private var scratchAfterTokens = IntArray(0)
    private val scoreBuffer = DoubleArray(4)
    private val probBuffer = DoubleArray(4)

    override fun chooseMove(view: GameSnapshot, roll: Int, legal: List<Move>): Move {
        require(legal.isNotEmpty()) { "Legal moves must not be empty" }
        val dedup = Evaluator.deduplicateMovesBySteps(legal, view.tokenSteps)
        if (dedup.size == 1) return dedup[0]

        val seatCount = view.seatArms.size
        val tokenCount = view.tokenSteps.size
        if (scratchSeatStarts.size != seatCount) {
            scratchSeatStarts = IntArray(seatCount)
        }
        for (s in 0 until seatCount) {
            scratchSeatStarts[s] = view.board.start(view.seatArms[s])
        }
        if (scratchTokens.size != tokenCount) {
            scratchTokens = IntArray(tokenCount)
            scratchAfterTokens = IntArray(tokenCount)
        }
        for (t in 0 until tokenCount) {
            scratchTokens[t] = view.tokenSteps[t]
        }

        val seat = view.currentSeat
        var bestIdx = 0
        var maxScore = Double.NEGATIVE_INFINITY
        for (i in dedup.indices) {
            val s = Evaluator.scoreOnePlyFromArrays(
                board = view.board,
                seatCount = seatCount,
                seatStarts = scratchSeatStarts,
                tokens = scratchTokens,
                scratchAfterTokens = scratchAfterTokens,
                seat = seat,
                token = dedup[i].token,
                roll = roll,
                weights = weights,
                includeSafetyAndRisk = includeSafetyAndRisk,
            )
            scoreBuffer[i] = s
            if (s > maxScore) {
                maxScore = s
                bestIdx = i
            }
        }

        if (temperature <= 0.0) {
            return dedup[bestIdx]
        }

        var sumExp = 0.0
        for (i in dedup.indices) {
            val w = exp((scoreBuffer[i] - maxScore) / temperature)
            probBuffer[i] = w
            sumExp += w
        }
        if (sumExp <= 0.0 || !sumExp.isFinite()) {
            return dedup[bestIdx]
        }

        val target = rng.nextDouble() * sumExp
        var cumulative = 0.0
        for (i in 0 until dedup.size - 1) {
            cumulative += probBuffer[i]
            if (target < cumulative) {
                return dedup[i]
            }
        }
        return dedup[dedup.size - 1]
    }
}

/**
 * Search telemetry counters exposed by [HardBot] for tests, `:sim`, and latency benchmarks.
 */
data class HardSearchStats(
    val totalDecisions: Long = 0L,
    val searchedDecisions: Long = 0L,
    val nodeCapHits: Long = 0L,
    val timeCapHits: Long = 0L,
    val totalLeavesEvaluated: Long = 0L,
    val maxLeavesInDecision: Int = 0,
    val maxBonusDepthSeen: Int = 0,
) {
    val capHits: Long get() = nodeCapHits + timeCapHits
    val capHitRate: Double
        get() = if (searchedDecisions == 0L) 0.0 else capHits.toDouble() / searchedDecisions.toDouble()
    val avgLeavesPerSearch: Double
        get() = if (searchedDecisions == 0L) 0.0 else totalLeavesEvaluated.toDouble() / searchedDecisions.toDouble()
}

/**
 * Hard bot implementing full-round (2-ply) expectimax with preallocated search buffers
 * (`newSearchCopy` / `copyInto`), cutoff-1 own bonus roll, `forcePassTurnForSearch()` opponent
 * turn truncation, and leaf-node / wall-clock fallback to deterministic Medium (`T = 0`)
 * (Section 8.5).
 *
 * Opponents are modelled as deterministic Medium (`T = 0`) players including `moveBonus`
 * (matching real Medium play).
 */
class HardBot(
    val weights: AiWeights = AiWeights.DEFAULT,
    val maxLeafNodes: Int = DEFAULT_MAX_LEAF_NODES,
    val timeLimitMs: Long = Long.MAX_VALUE,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : Bot {

    init {
        require(maxLeafNodes >= 1) { "maxLeafNodes must be >= 1, got $maxLeafNodes" }
    }

    private var cachedBoard: BoardSpec? = null
    private var cachedSeatArms: List<Int>? = null
    private var cachedRules: RulesConfig? = null
    private var bufMove: LudoEngine? = null
    private var bufBonusRoll: LudoEngine? = null
    private var bufBonusMove: LudoEngine? = null
    private var oppBufs: Array<LudoEngine> = emptyArray()
    private var oppSeatStarts = IntArray(0)
    private var oppTokens = IntArray(0)
    private var oppAfterTokens = IntArray(0)
    private val oppOrder = IntArray(4)
    private val rootDedupTokens = IntArray(4)
    private val bonusDedupTokens = IntArray(4)
    private val oppDedupTokens = IntArray(4)

    // Preallocated zero-allocation leaf scratch buffers
    private val leafSteps = IntArray(4)
    private val leafTv = DoubleArray(4)
    private val myHomeCounts = IntArray(6)
    private val seatHomeCounts = IntArray(6)
    private var oppBonusAcc = DoubleArray(0)
    private var oppTokVal = DoubleArray(0)

    // Cached rules & board constants
    private var exitMask = 0
    private var exactFinish = true
    private var bonusOnSix = true
    private var bonusOnCapture = true
    private var bonusOnFinish = true
    private var forfeitOnThreeSixes = true
    private var parFinishTokenVal = 104.0

    // Per-leaf threat bitmask table: threat[opp * loop + sq] = bitmask of rolls (bit r)
    // with which `opp` can capture on loop square `sq`.
    private var threat = IntArray(0)

    private var totalDecisions: Long = 0L
    private var searchedDecisions: Long = 0L
    private var nodeCapHits: Long = 0L
    private var timeCapHits: Long = 0L
    private var totalLeavesEvaluated: Long = 0L
    private var maxLeavesInDecision: Int = 0
    private var maxBonusDepthSeen: Int = 0

    // Per-decision search state
    private var currentLeafCount: Int = 0
    private var searchAbortedByNodeCap: Boolean = false
    private var searchAbortedByTimeCap: Boolean = false
    private var decisionStartMark: TimeMark? = null

    fun stats(): HardSearchStats = HardSearchStats(
        totalDecisions = totalDecisions,
        searchedDecisions = searchedDecisions,
        nodeCapHits = nodeCapHits,
        timeCapHits = timeCapHits,
        totalLeavesEvaluated = totalLeavesEvaluated,
        maxLeavesInDecision = maxLeavesInDecision,
        maxBonusDepthSeen = maxBonusDepthSeen,
    )

    fun resetStats() {
        totalDecisions = 0L
        searchedDecisions = 0L
        nodeCapHits = 0L
        timeCapHits = 0L
        totalLeavesEvaluated = 0L
        maxLeavesInDecision = 0
        maxBonusDepthSeen = 0
    }

    override fun chooseMove(view: GameSnapshot, roll: Int, legal: List<Move>): Move {
        require(legal.isNotEmpty()) { "Legal moves must not be empty" }
        check(view.phase != GamePhase.GameOver) { "HardBot cannot search on a GameOver snapshot" }

        totalDecisions++
        val dedup = Evaluator.deduplicateMovesBySteps(legal, view.tokenSteps)
        if (dedup.size == 1) {
            return dedup[0]
        }

        searchedDecisions++
        val root = LudoEngine.fromSnapshotForSearch(view)
        ensureBuffers(root)

        val me = view.currentSeat
        currentLeafCount = 0
        searchAbortedByNodeCap = false
        searchAbortedByTimeCap = false
        decisionStartMark = if (timeLimitMs < Long.MAX_VALUE) timeSource.markNow() else null
        java.util.Arrays.fill(oppBonusAcc, 0.0)

        val rootCount = dedup.size
        for (i in 0 until rootCount) {
            rootDedupTokens[i] = dedup[i].token
        }

        var bestToken = rootDedupTokens[0]
        var bestValue = Double.NEGATIVE_INFINITY
        val moveBuf = bufMove!!

        for (i in 0 until rootCount) {
            if (checkBudget()) break
            java.util.Arrays.fill(oppBonusAcc, 0.0)
            val candidateToken = rootDedupTokens[i]
            root.copyInto(moveBuf)
            moveBuf.play(Move(candidateToken))

            val value = if (isTerminalForMe(moveBuf, me)) {
                recordLeaf()
                terminalValue(moveBuf, me)
            } else if (moveBuf.currentSeat == me) {
                expandOwnBonusRoll(moveBuf, me, bonusDepth = 1)
            } else {
                expandOpponentsFromEntry(moveBuf, me)
            }

            if (searchAbortedByNodeCap || searchAbortedByTimeCap) break

            if (value > bestValue) {
                bestValue = value
                bestToken = candidateToken
            }
        }

        totalLeavesEvaluated += currentLeafCount
        if (currentLeafCount > maxLeavesInDecision) {
            maxLeavesInDecision = currentLeafCount
        }

        if (searchAbortedByNodeCap || searchAbortedByTimeCap) {
            if (searchAbortedByNodeCap) nodeCapHits++
            if (searchAbortedByTimeCap) timeCapHits++
            return mediumBestMove(root, me, roll, rootDedupTokens, rootCount)
        }

        return Move(bestToken)
    }

    private fun expandOwnBonusRoll(afterMyMove: LudoEngine, me: Int, bonusDepth: Int): Double {
        check(bonusDepth <= 1) { "Hard bonus expansion depth must never exceed 1, got $bonusDepth" }
        if (bonusDepth > maxBonusDepthSeen) {
            maxBonusDepthSeen = bonusDepth
        }

        val bonusRollBuf = bufBonusRoll!!
        val bonusMoveBuf = bufBonusMove!!
        var sum = 0.0

        for (r in 1..6) {
            if (checkBudget()) return 0.0
            afterMyMove.copyInto(bonusRollBuf)
            val rollEvents = bonusRollBuf.rollWith(r)

            val branchValue = when {
                containsForfeit(rollEvents) -> {
                    expandOpponentsFromEntry(bonusRollBuf, me)
                }
                containsNoLegalMove(rollEvents) -> {
                    if (bonusRollBuf.currentSeat == me) {
                        bonusRollBuf.forcePassTurnForSearch()
                    }
                    expandOpponentsFromEntry(bonusRollBuf, me)
                }
                else -> {
                    val replyLegal = bonusRollBuf.legalMoves()
                    val replyCount = Evaluator.deduplicateTokensFromEngine(
                        legal = replyLegal,
                        engine = bonusRollBuf,
                        outTokens = bonusDedupTokens,
                    )
                    var bestReply = Double.NEGATIVE_INFINITY
                    for (j in 0 until replyCount) {
                        if (checkBudget()) return 0.0
                        val replyToken = bonusDedupTokens[j]
                        bonusRollBuf.copyInto(bonusMoveBuf)
                        bonusMoveBuf.play(Move(replyToken))

                        val replyVal = if (isTerminalForMe(bonusMoveBuf, me)) {
                            recordLeaf()
                            terminalValue(bonusMoveBuf, me)
                        } else if (bonusMoveBuf.currentSeat == me) {
                            // Cutoff = 1: do not expand another bonus roll ply.
                            if (checkBudget()) return 0.0
                            recordLeaf()
                            leaf(bonusMoveBuf, me, isBonusCutoff = true)
                        } else {
                            expandOpponentsFromEntry(bonusMoveBuf, me)
                        }

                        if (searchAbortedByNodeCap || searchAbortedByTimeCap) return 0.0
                        if (replyVal > bestReply) {
                            bestReply = replyVal
                        }
                    }
                    bestReply
                }
            }

            if (searchAbortedByNodeCap || searchAbortedByTimeCap) return 0.0
            sum += branchValue
        }

        return sum / 6.0
    }

    private fun expandOpponentsFromEntry(entry: LudoEngine, me: Int): Double {
        if (isTerminalForMe(entry, me)) {
            recordLeaf()
            return terminalValue(entry, me)
        }

        val seatCount = entry.seatCount
        val startSeat = entry.currentSeat
        var oppCount = 0
        for (offset in 0 until seatCount) {
            val candidate = (startSeat + offset) % seatCount
            if (candidate != me && entry.rankOf(candidate) == 0) {
                oppOrder[oppCount++] = candidate
            }
        }

        if (oppCount == 0) {
            if (checkBudget()) return 0.0
            recordLeaf()
            return leaf(entry, me, isBonusCutoff = false)
        }

        return expandOpponentDepth(entry, me, oppDepth = 0, oppCount = oppCount)
    }

    private fun expandOpponentDepth(
        prevState: LudoEngine,
        me: Int,
        oppDepth: Int,
        oppCount: Int,
    ): Double {
        if (oppDepth >= oppCount) {
            if (checkBudget()) return 0.0
            recordLeaf()
            return leaf(prevState, me, isBonusCutoff = false)
        }

        val opp = oppOrder[oppDepth]
        check(prevState.currentSeat == opp) {
            "Expected currentSeat=$opp at oppDepth=$oppDepth, got ${prevState.currentSeat}"
        }

        val oppBuf = oppBufs[oppDepth]
        var sum = 0.0

        for (r in 1..6) {
            if (checkBudget()) return 0.0
            prevState.copyInto(oppBuf)
            val rollEvents = oppBuf.rollWith(r)

            val branchValue = when {
                containsForfeit(rollEvents) -> {
                    expandOpponentDepth(oppBuf, me, oppDepth + 1, oppCount)
                }
                containsNoLegalMove(rollEvents) -> {
                    if (oppBuf.currentSeat == opp) {
                        oppBuf.forcePassTurnForSearch()
                    }
                    expandOpponentDepth(oppBuf, me, oppDepth + 1, oppCount)
                }
                else -> {
                    val legal = oppBuf.legalMoves()
                    val count = Evaluator.deduplicateTokensFromEngine(
                        legal = legal,
                        engine = oppBuf,
                        outTokens = oppDedupTokens,
                    )
                    val bestMove = mediumBestMove(oppBuf, opp, r, oppDedupTokens, count)
                    oppBuf.play(bestMove)

                    if (isTerminalForMe(oppBuf, me)) {
                        recordLeaf()
                        terminalValue(oppBuf, me)
                    } else if (oppBuf.currentSeat == opp) {
                        val canWinNow = canWinOnNextRoll(oppBuf, opp, oppBuf.consecutiveSixes)
                        val credit = truncatedOppBonusCredit(oppBuf, opp, canWinNow)
                        oppBuf.forcePassTurnForSearch()
                        val prevAcc = oppBonusAcc[opp]
                        oppBonusAcc[opp] = prevAcc + credit
                        val cont = expandOpponentDepth(oppBuf, me, oppDepth + 1, oppCount)
                        oppBonusAcc[opp] = prevAcc
                        if (searchAbortedByNodeCap || searchAbortedByTimeCap) {
                            0.0
                        } else if (canWinNow && oppBuf.rules.endCondition == EndCondition.FIRST_FINISHER) {
                            (-WIN + 5.0 * cont) / 6.0
                        } else {
                            cont
                        }
                    } else {
                        expandOpponentDepth(oppBuf, me, oppDepth + 1, oppCount)
                    }
                }
            }

            if (searchAbortedByNodeCap || searchAbortedByTimeCap) return 0.0
            sum += branchValue
        }

        return sum / 6.0
    }

    // ------------------------------------------------------------------------------------
    // Leaf evaluation (1-roll me-to-roll lookahead with exact home & threat tables)
    // ------------------------------------------------------------------------------------

    private fun leaf(e: LudoEngine, me: Int, isBonusCutoff: Boolean): Double {
        buildThreat(e)
        return leafLookaheadLinear(e, me, isBonusCutoff)
    }

    private fun buildThreat(e: LudoEngine) {
        val board = e.board
        val loop = board.loop
        val mainLast = board.mainLast
        val n = e.seatCount
        java.util.Arrays.fill(threat, 0, n * loop, 0)
        for (opp in 0 until n) {
            if (e.rankOf(opp) != 0) continue
            val start = e.seatStart(opp)
            val ob = opp * 4
            val row = opp * loop
            for (k in 0 until 4) {
                val os = e.stepsOf(ob + k)
                if (os < 1 || os > mainLast) continue
                var oa = start + os - 1
                if (oa >= loop) oa -= loop
                for (r in 1..6) {
                    if (os + r <= mainLast) {
                        var sq = oa + r
                        if (sq >= loop) sq -= loop
                        threat[row + sq] = threat[row + sq] or (1 shl r)
                    }
                }
            }
        }
    }

    private fun leafLookaheadLinear(e: LudoEngine, me: Int, isBonusCutoff: Boolean): Double {
        val n = e.seatCount
        val board = e.board
        val finish = board.finish
        val mainLast = board.mainLast
        val homeFirst = board.homeFirst
        val homeLast = board.homeLast
        val w = weights
        val useExactHome = exactFinish

        var sumOpp = 0.0
        var maxOpp = Double.NEGATIVE_INFINITY
        var cnt = 0
        for (s in 0 until n) {
            if (s != me && e.rankOf(s) == 0) {
                var v = seatValue(e, s, excludeThreatSeat = me, storeTokVals = true) + oppBonusAcc[s]
                if (isBonusCutoff) v += expectedOppTurnGain(e, s)
                sumOpp += v
                if (v > maxOpp) maxOpp = v
                cnt++
            }
        }
        if (cnt == 0) return terminalValueForWin(e)
        val meanOpp = sumOpp / cnt
        val capW = w.opponentWeight / cnt

        val base = me * 4
        val myStart = e.seatStart(me)
        var mineTotal = 0.0
        var myFinished = 0
        if (useExactHome) {
            for (d in 1..5) myHomeCounts[d] = 0
        }
        for (k in 0 until 4) {
            val st = e.stepsOf(base + k)
            leafSteps[k] = st
            if (st == finish) myFinished++
            val tv = tokenValue(e, me, myStart, st, excludeThreatSeat = -1)
            leafTv[k] = tv
            mineTotal += tv
            if (useExactHome && st in homeFirst..homeLast) myHomeCounts[finish - st]++
        }
        if (useExactHome) {
            for (d in 1..5) {
                val c = myHomeCounts[d]
                if (c >= 2) mineTotal -= (c * (c - 1) * 0.5) * HOME_DUP_PENALTY[d]
            }
        }

        val consecSixes = e.consecutiveSixes
        var expSum = 0.0
        for (r in 1..6) {
            if (r == 6 && forfeitOnThreeSixes && consecSixes >= 2) continue
            var best = Double.NEGATIVE_INFINITY
            for (k in 0 until 4) {
                val st = leafSteps[k]
                var dup = false
                for (j in 0 until k) {
                    if (leafSteps[j] == st) {
                        dup = true
                        break
                    }
                }
                if (dup) continue
                val legal = when {
                    st == 0 -> ((exitMask shr r) and 1) != 0
                    st < finish -> !exactFinish || st + r <= finish
                    else -> false
                }
                if (!legal) continue
                val ns = if (st == 0) 1 else minOf(st + r, finish)
                if (myFinished == 3 && ns == finish) {
                    best = WIN - (mineTotal - w.opponentWeight * meanOpp - OPP_MAX_WEIGHT * maxOpp)
                    break
                }
                var gain = tokenValue(e, me, myStart, ns, excludeThreatSeat = -1) - leafTv[k]
                if (useExactHome) {
                    if (st in homeFirst..homeLast) {
                        val oldC = myHomeCounts[finish - st]
                        if (oldC >= 2) gain += (oldC - 1) * HOME_DUP_PENALTY[finish - st]
                    }
                    if (ns in homeFirst..homeLast) {
                        val newC = myHomeCounts[finish - ns]
                        if (newC >= 1) gain -= newC * HOME_DUP_PENALTY[finish - ns]
                    }
                }
                var captured = false
                if (ns in 1..mainLast) {
                    val abs = board.absIndex(myStart, ns)
                    if (!board.isSafe(abs)) {
                        for (opp in 0 until n) {
                            if (opp == me || e.rankOf(opp) != 0) continue
                            val os = e.seatStart(opp)
                            val ob = opp * 4
                            for (j in 0 until 4) {
                                val ost = e.stepsOf(ob + j)
                                if (ost in 1..mainLast && board.absIndex(os, ost) == abs) {
                                    gain += capW * oppTokVal[ob + j].coerceAtLeast(0.0)
                                    captured = true
                                }
                            }
                        }
                    }
                }
                val extra = (bonusOnCapture && captured) || (bonusOnFinish && ns == finish) || (bonusOnSix && r == 6)
                if (extra) {
                    val nextC6 = if (r == 6) consecSixes + 1 else 0
                    val bScale = if (forfeitOnThreeSixes && nextC6 >= 2) SIX_FORFEIT_BONUS_SCALE else 1.0
                    gain += bScale * BONUS_VAL
                }
                if (gain > best) best = gain
            }
            expSum += if (best == Double.NEGATIVE_INFINITY) 0.0 else best
        }
        return mineTotal + expSum / 6.0 - w.opponentWeight * meanOpp - OPP_MAX_WEIGHT * maxOpp
    }

    private fun seatValue(
        e: LudoEngine,
        seat: Int,
        excludeThreatSeat: Int,
        storeTokVals: Boolean,
    ): Double {
        val board = e.board
        val finish = board.finish
        val mainLast = board.mainLast
        val homeFirst = board.homeFirst
        val homeLast = board.homeLast
        val useExactHome = exactFinish
        val w = weights

        val base = seat * 4
        val start = e.seatStart(seat)
        var score = 0.0
        if (useExactHome) {
            for (d in 1..5) seatHomeCounts[d] = 0
        }

        for (k in 0 until 4) {
            val st = e.stepsOf(base + k)
            val tv = tokenValue(e, seat, start, st, excludeThreatSeat)
            if (storeTokVals) oppTokVal[base + k] = tv
            score += tv
            if (useExactHome && st in homeFirst..homeLast) {
                seatHomeCounts[finish - st]++
            }
        }

        if (useExactHome) {
            for (d in 1..5) {
                val c = seatHomeCounts[d]
                if (c >= 2) score -= (c * (c - 1) * 0.5) * HOME_DUP_PENALTY[d]
            }
        }

        for (i in 0 until 4) {
            val si = e.stepsOf(base + i)
            if (si !in 1..mainLast) continue
            for (j in i + 1 until 4) {
                if (e.stepsOf(base + j) == si) {
                    val absSq = board.absIndex(start, si)
                    if (!board.isSafe(absSq)) {
                        val p = hitProbExcluding(e, seat, absSq, excludeThreatSeat)
                        if (p > 0.0) {
                            score -= STACK_RISK_EXTRA * w.riskWeight * p * (si + w.riskBaseOffset)
                        }
                    }
                }
            }
        }
        return score
    }

    private fun tokenValue(
        e: LudoEngine,
        seat: Int,
        seatStart: Int,
        steps: Int,
        excludeThreatSeat: Int,
    ): Double {
        val board = e.board
        if (steps == 0 || steps >= board.homeFirst) {
            return nonLoopTokenValue(board, steps)
        }
        val w = weights
        var score = w.exit + steps * w.progress
        val absSq = board.absIndex(seatStart, steps)
        if (board.isSafe(absSq)) return score + w.safeSquare
        val p = hitProbExcluding(e, seat, absSq, excludeThreatSeat)
        score -= w.riskWeight * p * (steps + w.riskBaseOffset)
        return score
    }

    private fun nonLoopTokenValue(board: BoardSpec, steps: Int): Double {
        if (steps == 0) return 0.0
        val w = weights
        if (exactFinish) {
            return if (steps == board.finish) {
                parFinishTokenVal
            } else {
                // Exact Geometric(1/6) plateau across homeFirst..homeLast
                w.exit + board.homeFirst * w.progress + w.homeColumn
            }
        }
        val score = w.exit + steps * w.progress
        return if (steps == board.finish) score + w.finished else score + w.homeColumn
    }

    /** Exact one-roll hit probability excluding [excludeSeat] if >= 0. */
    private fun hitProbExcluding(e: LudoEngine, target: Int, absSq: Int, excludeSeat: Int): Double {
        val loop = e.board.loop
        var survive = 1.0
        for (opp in 0 until e.seatCount) {
            if (opp == target || opp == excludeSeat) continue
            val mask = threat[opp * loop + absSq]
            if (mask != 0) {
                survive *= (1.0 - mask.countOneBits() / 6.0)
            }
        }
        return 1.0 - survive
    }

    /** True if [seat] has 3 finished tokens and its 4th token can legally finish on the next roll. */
    private fun canWinOnNextRoll(e: LudoEngine, seat: Int, consecSixes: Int): Boolean {
        val board = e.board
        val finish = board.finish
        val base = seat * 4
        var finCnt = 0
        var lastSteps = 0
        for (k in 0 until 4) {
            val st = e.stepsOf(base + k)
            if (st == finish) finCnt++ else lastSteps = st
        }
        if (finCnt != 3 || lastSteps == 0) return false
        val d = finish - lastSteps
        if (d !in 1..6) return false
        if (d == 6 && forfeitOnThreeSixes && consecSixes >= 2) return false
        return true
    }

    /** Expected pip credit for a truncated opponent bonus roll (0 extra leaves). */
    private fun truncatedOppBonusCredit(e: LudoEngine, opp: Int, canWinNow: Boolean): Double {
        val board = e.board
        val base = opp * 4
        if (canWinNow) {
            // If 4th token is already in homeFirst..homeLast, missing on the 5/6 branch makes 0 expected-turn progress.
            for (k in 0 until 4) {
                val st = e.stepsOf(base + k)
                if (st != board.finish) {
                    return if (st >= board.homeFirst && exactFinish) 0.0 else BONUS_VAL
                }
            }
        }
        val atTwoSixes = forfeitOnThreeSixes && e.consecutiveSixes >= 2
        var credit = if (atTwoSixes) SIX_FORFEIT_BONUS_SCALE * BONUS_VAL else BONUS_VAL
        if (!atTwoSixes) {
            for (k in 0 until 4) {
                if (e.stepsOf(base + k) == 0) {
                    credit += 2.5
                    break
                }
            }
        }
        return credit
    }

    /** Expected pip advance of one normal opponent turn (for bonus-cutoff tempo compensation). */
    private fun expectedOppTurnGain(e: LudoEngine, opp: Int): Double {
        val base = opp * 4
        var inYard = 0
        for (k in 0 until 4) if (e.stepsOf(base + k) == 0) inYard++
        return when {
            inYard == 4 -> 5.5
            inYard > 0 -> 6.5
            else -> 4.5
        }
    }

    private fun terminalValueForWin(e: LudoEngine): Double {
        if (e.rules.endCondition == EndCondition.FIRST_FINISHER) return WIN
        val n = e.seatCount
        var finishedCnt = 0
        for (s in 0 until n) if (e.rankOf(s) > 0) finishedCnt++
        return WIN * (1.0 - 2.0 * finishedCnt / (n - 1).toDouble())
    }

    /**
     * Deterministic Medium (`T = 0`) move choice including `moveBonus` (matching Medium play).
     */
    private fun mediumBestMove(
        engine: LudoEngine,
        seat: Int,
        roll: Int,
        dedupTokens: IntArray,
        count: Int,
    ): Move {
        if (count == 1) return Move(dedupTokens[0])

        val seatCount = engine.seatCount
        val totalTokens = seatCount * 4
        for (s in 0 until seatCount) {
            oppSeatStarts[s] = engine.seatStart(s)
        }
        for (t in 0 until totalTokens) {
            oppTokens[t] = engine.stepsOf(t)
        }

        var bestToken = dedupTokens[0]
        var bestScore = Double.NEGATIVE_INFINITY
        for (i in 0 until count) {
            val tok = dedupTokens[i]
            val score = Evaluator.scoreOnePlyFromArrays(
                board = engine.board,
                seatCount = seatCount,
                seatStarts = oppSeatStarts,
                tokens = oppTokens,
                scratchAfterTokens = oppAfterTokens,
                seat = seat,
                token = tok,
                roll = roll,
                weights = weights,
                includeSafetyAndRisk = true,
            )
            if (score > bestScore) {
                bestScore = score
                bestToken = tok
            }
        }
        return Move(bestToken)
    }

    private fun isTerminalForMe(engine: LudoEngine, me: Int): Boolean {
        if (engine.phase == GamePhase.GameOver) return true
        return engine.rules.endCondition == EndCondition.FULL_RANKING && engine.rankOf(me) > 0
    }

    private fun terminalValue(engine: LudoEngine, me: Int): Double =
        when (engine.rules.endCondition) {
            EndCondition.FIRST_FINISHER -> {
                if (engine.finishedSeatsFirstOrNull() == me) WIN else -WIN
            }
            EndCondition.FULL_RANKING -> {
                val rank = engine.rankOf(me)
                if (rank > 0) {
                    WIN * (1.0 - 2.0 * (rank - 1).toDouble() / (engine.seatCount - 1).toDouble())
                } else {
                    -WIN
                }
            }
        }

    private fun recordLeaf() {
        currentLeafCount++
    }

    private fun checkBudget(): Boolean {
        if (searchAbortedByNodeCap || searchAbortedByTimeCap) return true
        if (currentLeafCount >= maxLeafNodes) {
            searchAbortedByNodeCap = true
            return true
        }
        val start = decisionStartMark
        if (start != null && (currentLeafCount and 63) == 0) {
            if (start.elapsedNow().inWholeMilliseconds >= timeLimitMs) {
                searchAbortedByTimeCap = true
                return true
            }
        }
        return false
    }

    private fun ensureBuffers(root: LudoEngine) {
        val board = root.board
        val seatArms = root.seatArms
        val rules = root.rules
        if (cachedBoard == board && cachedSeatArms == seatArms && cachedRules == rules && bufMove != null) {
            return
        }
        cachedBoard = board
        cachedSeatArms = seatArms
        cachedRules = rules

        exactFinish = rules.exactFinish
        bonusOnSix = rules.bonusOnSix
        bonusOnCapture = rules.bonusOnCapture
        bonusOnFinish = rules.bonusOnFinish
        forfeitOnThreeSixes = rules.threeSixes == ThreeSixesPolicy.FORFEIT_TURN

        var m = 0
        for (r in rules.exitRolls) m = m or (1 shl r)
        exitMask = m

        val w = weights
        parFinishTokenVal = if (exactFinish) {
            w.exit + board.homeFirst * w.progress + w.homeColumn + PARALLEL_FINISH_GAIN
        } else {
            w.exit + board.finish * w.progress + w.finished
        }

        bufMove = root.newSearchCopy()
        bufBonusRoll = root.newSearchCopy()
        bufBonusMove = root.newSearchCopy()
        threat = IntArray(root.seatCount * board.loop)
        val oppCount = root.seatCount - 1
        oppBufs = Array(oppCount) { root.newSearchCopy() }
        oppSeatStarts = IntArray(root.seatCount)
        oppTokens = IntArray(root.seatCount * 4)
        oppAfterTokens = IntArray(root.seatCount * 4)
        oppBonusAcc = DoubleArray(root.seatCount)
        oppTokVal = DoubleArray(root.seatCount * 4)
    }

    private fun containsForfeit(events: List<GameEvent>): Boolean {
        for (i in events.indices) {
            if (events[i] is GameEvent.TurnForfeited) return true
        }
        return false
    }

    private fun containsNoLegalMove(events: List<GameEvent>): Boolean {
        for (i in events.indices) {
            if (events[i] is GameEvent.NoLegalMove) return true
        }
        return false
    }

    companion object {
        const val WIN: Double = 100_000.0
        const val DEFAULT_MAX_LEAF_NODES: Int = 20_000
        const val DEFAULT_APP_TIME_LIMIT_MS: Long = 250L

        private const val BONUS_VAL: Double = 6.0
        private const val OPP_MAX_WEIGHT: Double = 0.5
        private const val STACK_RISK_EXTRA: Double = 0.35
        private const val PARALLEL_FINISH_GAIN: Double = 12.0
        private const val SIX_FORFEIT_BONUS_SCALE: Double = 0.60
        private val HOME_DUP_PENALTY = doubleArrayOf(0.0, 9.8, 5.5, 4.1, 3.0, 2.2)
    }
}
