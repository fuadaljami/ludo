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

        val rootCount = dedup.size
        for (i in 0 until rootCount) {
            rootDedupTokens[i] = dedup[i].token
        }

        var bestToken = rootDedupTokens[0]
        var bestValue = Double.NEGATIVE_INFINITY
        val moveBuf = bufMove!!

        for (i in 0 until rootCount) {
            if (checkBudget()) break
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
                            Evaluator.evaluateHardLeaf(bonusMoveBuf, me, weights)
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
            return Evaluator.evaluateHardLeaf(entry, me, weights)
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
            return Evaluator.evaluateHardLeaf(prevState, me, weights)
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
                    } else {
                        if (oppBuf.currentSeat == opp) {
                            oppBuf.forcePassTurnForSearch()
                        }
                        expandOpponentDepth(oppBuf, me, oppDepth + 1, oppCount)
                    }
                }
            }

            if (searchAbortedByNodeCap || searchAbortedByTimeCap) return 0.0
            sum += branchValue
        }

        return sum / 6.0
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
        bufMove = root.newSearchCopy()
        bufBonusRoll = root.newSearchCopy()
        bufBonusMove = root.newSearchCopy()
        val oppCount = root.seatCount - 1
        oppBufs = Array(oppCount) { root.newSearchCopy() }
        oppSeatStarts = IntArray(root.seatCount)
        oppTokens = IntArray(root.seatCount * 4)
        oppAfterTokens = IntArray(root.seatCount * 4)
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
    }
}
