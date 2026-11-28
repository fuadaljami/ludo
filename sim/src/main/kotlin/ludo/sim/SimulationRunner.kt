package ludo.sim

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import ludo.ai.AiTier
import ludo.ai.AiWeights
import ludo.ai.Bot
import ludo.ai.BotRng
import ludo.ai.Evaluator
import ludo.ai.GreedyBot
import ludo.ai.HardBot
import ludo.ai.HardSearchStats
import ludo.ai.RandomBot
import ludo.ai.createBot
import ludo.engine.BoardSpec
import ludo.engine.GameEvent
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.LudoEngine
import ludo.engine.RulesConfig
import ludo.engine.SplitMix64
import ludo.engine.SplitMix64Dice
import ludo.engine.defaultSeatArms

/** Parsed CLI configuration for a headless simulation run. */
data class SimConfig(
    val games: Int,
    val arms: Int,
    val seats: Int,
    val bots: List<String>,
    val seed: Long,
    val rotateSeats: Boolean,
    val assertInvariants: Boolean,
    val assertSymmetry: Boolean = false,
    val maxTurns: Int = 10_000,
    val threads: Int = 1,
    val benchmarkHardSamples: Int = 0,
) {
    init {
        require(games >= 1) { "--games must be >= 1, got $games" }
        require(arms == 4 || arms == 5) { "--arms must be 4 or 5, got $arms" }
        require(seats in 2..arms) { "--seats must be in 2..$arms, got $seats" }
        require(bots.size == seats) { "--bots count (${bots.size}) must match --seats ($seats)" }
        require(maxTurns >= 1) { "--max-turns must be >= 1, got $maxTurns" }
        require(threads >= 1) { "--threads must be >= 1, got $threads" }
        require(benchmarkHardSamples >= 0) { "--benchmark-hard-samples must be >= 0, got $benchmarkHardSamples" }
    }
}

/** Wilson 95% binomial confidence interval and standard error for a win rate. */
data class WinRateStats(
    val wins: Int,
    val games: Int,
    val rate: Double,
    val ciLow: Double,
    val ciHigh: Double,
    val standardError: Double,
) {
    companion object {
        private const val Z_95 = 1.959963984540054

        fun compute(wins: Int, games: Int): WinRateStats {
            val n = games.toDouble()
            val p = wins.toDouble() / n
            val z2 = Z_95 * Z_95
            val denom = 1.0 + z2 / n
            val center = (p + z2 / (2.0 * n)) / denom
            val margin = Z_95 * sqrt((p * (1.0 - p) + z2 / (4.0 * n)) / n) / denom
            val se = sqrt(p * (1.0 - p) / n)
            return WinRateStats(
                wins = wins,
                games = games,
                rate = p,
                ciLow = max(0.0, center - margin),
                ciHigh = minOf(1.0, center + margin),
                standardError = se,
            )
        }
    }
}

/** Rotational symmetry check result per Section 9.4.1. */
data class SymmetryCheckResult(
    val expectedRate: Double,
    val tolerance: Double,
    val maxDeviation: Double,
    val passed: Boolean,
)

/** Latency benchmark summary for HardBot on sampled mid-game positions. */
data class HardLatencyReport(
    val samples: Int,
    val p50Ms: Double,
    val p95Ms: Double,
    val p99Ms: Double,
    val maxMs: Double,
    val searchStats: HardSearchStats,
)

/** Aggregate output of a simulation batch. */
data class SimResult(
    val config: SimConfig,
    val seatWins: IntArray,
    val botWins: IntArray,
    val seatStats: List<WinRateStats>,
    val botStats: List<WinRateStats>,
    val avgTurns: Double,
    val avgCaptures: Double,
    val elapsedMillis: Long,
    val gamesPerSec: Double,
    val invariantViolations: Int,
    val maxTurnsExceeded: Int,
    val firstViolations: List<String>,
    val symmetryCheck: SymmetryCheckResult?,
    val hardSearchStats: HardSearchStats? = null,
    val hardLatencyReport: HardLatencyReport? = null,
) {
    val passed: Boolean
        get() = invariantViolations == 0 &&
            maxTurnsExceeded == 0 &&
            (!config.assertSymmetry || (symmetryCheck?.passed == true))
}

private data class GameOutcome(
    val winnerSeat: Int,
    val winnerBotSlot: Int,
    val turns: Int,
    val captures: Int,
    val maxTurnsExceeded: Boolean,
    val violations: List<String>,
    val hardStats: HardSearchStats,
)

/**
 * Executes deterministic, reproducible Ludo bot-vs-bot simulations.
 */
object SimulationRunner {

    fun createBot(
        name: String,
        seed: Long,
        weights: AiWeights = AiWeights.DEFAULT,
    ): Bot = when (name.lowercase()) {
        "random" -> RandomBot(BotRng(seed))
        "greedy" -> GreedyBot()
        "easy" -> createBot(AiTier.EASY, BotRng(seed), weights)
        "medium" -> createBot(AiTier.MEDIUM, BotRng(seed), weights)
        "hard" -> createBot(
            tier = AiTier.HARD,
            rng = BotRng(seed),
            weights = weights,
            timeLimitMs = Long.MAX_VALUE,
        )
        else -> throw IllegalArgumentException(
            "Unsupported bot '$name'. Supported bots: random, greedy, easy, medium, hard",
        )
    }

    fun validateBotNames(bots: List<String>) {
        for (name in bots) {
            when (name.lowercase()) {
                "random", "greedy", "easy", "medium", "hard" -> Unit
                else -> throw IllegalArgumentException(
                    "Unsupported bot '$name'. Supported bots: random, greedy, easy, medium, hard",
                )
            }
        }
    }

    fun run(
        config: SimConfig,
        weights: AiWeights = AiWeights.DEFAULT,
    ): SimResult {
        validateBotNames(config.bots)
        val board = BoardSpec(config.arms)
        val seatArms = defaultSeatArms(config.arms, config.seats)
        val rules = RulesConfig()
        val hasHard = config.bots.any { it.equals("hard", ignoreCase = true) }

        val startNanos = System.nanoTime()
        val outcomes: Array<GameOutcome> = if (config.threads <= 1 || config.games == 1) {
            Array(config.games) { gameIndex ->
                runSingleGame(config, board, seatArms, rules, weights, gameIndex)
            }
        } else {
            val workerCount = minOf(config.threads, config.games)
            val pool = Executors.newFixedThreadPool(workerCount)
            try {
                val chunkSize = (config.games + workerCount - 1) / workerCount
                val futures = (0 until workerCount).mapNotNull { workerIdx ->
                    val startIdx = workerIdx * chunkSize
                    val endIdx = minOf(config.games, startIdx + chunkSize)
                    if (startIdx >= endIdx) {
                        null
                    } else {
                        pool.submit(
                            Callable {
                                (startIdx until endIdx).map { gameIndex ->
                                    gameIndex to runSingleGame(config, board, seatArms, rules, weights, gameIndex)
                                }
                            },
                        )
                    }
                }
                val collected = arrayOfNulls<GameOutcome>(config.games)
                for (future in futures) {
                    for ((idx, outcome) in future.get()) {
                        collected[idx] = outcome
                    }
                }
                Array(config.games) { idx -> collected[idx]!! }
            } finally {
                pool.shutdown()
            }
        }

        val elapsedNanos = System.nanoTime() - startNanos
        val elapsedMillis = elapsedNanos / 1_000_000L
        val elapsedSec = max(1e-9, elapsedNanos / 1_000_000_000.0)
        val gamesPerSec = config.games / elapsedSec

        val seatWins = IntArray(config.seats)
        val botWins = IntArray(config.seats)
        var totalTurns = 0L
        var totalCaptures = 0L
        var invariantViolations = 0
        var maxTurnsExceeded = 0
        val firstViolations = ArrayList<String>(10)

        var hardTotalDecisions = 0L
        var hardSearchedDecisions = 0L
        var hardNodeCapHits = 0L
        var hardTimeCapHits = 0L
        var hardTotalLeaves = 0L
        var hardMaxLeaves = 0
        var hardMaxBonusDepth = 0

        for (outcome in outcomes) {
            if (outcome.winnerSeat >= 0) {
                seatWins[outcome.winnerSeat]++
                botWins[outcome.winnerBotSlot]++
            }
            totalTurns += outcome.turns
            totalCaptures += outcome.captures
            if (outcome.maxTurnsExceeded) {
                maxTurnsExceeded++
            }
            for (v in outcome.violations) {
                invariantViolations++
                if (firstViolations.size < 10) {
                    firstViolations += v
                }
            }
            if (hasHard) {
                val hs = outcome.hardStats
                hardTotalDecisions += hs.totalDecisions
                hardSearchedDecisions += hs.searchedDecisions
                hardNodeCapHits += hs.nodeCapHits
                hardTimeCapHits += hs.timeCapHits
                hardTotalLeaves += hs.totalLeavesEvaluated
                if (hs.maxLeavesInDecision > hardMaxLeaves) {
                    hardMaxLeaves = hs.maxLeavesInDecision
                }
                if (hs.maxBonusDepthSeen > hardMaxBonusDepth) {
                    hardMaxBonusDepth = hs.maxBonusDepthSeen
                }
            }
        }

        val seatStats = List(config.seats) { s -> WinRateStats.compute(seatWins[s], config.games) }
        val botStats = List(config.seats) { b -> WinRateStats.compute(botWins[b], config.games) }

        val isSymmetricLayout = (config.arms == 4 && (config.seats == 2 || config.seats == 4)) ||
            (config.arms == 5 && config.seats == 5)
        if (config.assertSymmetry) {
            require(config.rotateSeats) { "--assert-symmetry requires --rotate-seats" }
            require(isSymmetricLayout) {
                "--assert-symmetry is only valid on rotationally symmetric layouts (4/2, 4/4, 5/5), got ${config.arms}/${config.seats}"
            }
        }

        val allIdenticalBots = config.bots.map { it.lowercase() }.distinct().size == 1
        val symmetryCheck = if (config.rotateSeats && allIdenticalBots && isSymmetricLayout) {
            val expected = 1.0 / config.seats
            val tolerance = 3.5 * sqrt(expected * (1.0 - expected) / config.games.toDouble())
            val maxDev = seatStats.maxOf { abs(it.rate - expected) }
            SymmetryCheckResult(
                expectedRate = expected,
                tolerance = tolerance,
                maxDeviation = maxDev,
                passed = maxDev <= tolerance,
            )
        } else {
            null
        }

        val aggregatedHardStats = if (hasHard) {
            HardSearchStats(
                totalDecisions = hardTotalDecisions,
                searchedDecisions = hardSearchedDecisions,
                nodeCapHits = hardNodeCapHits,
                timeCapHits = hardTimeCapHits,
                totalLeavesEvaluated = hardTotalLeaves,
                maxLeavesInDecision = hardMaxLeaves,
                maxBonusDepthSeen = hardMaxBonusDepth,
            )
        } else {
            null
        }

        val latencyReport = if (config.benchmarkHardSamples > 0) {
            benchmarkHardLatency(
                arms = config.arms,
                seats = config.seats,
                samples = config.benchmarkHardSamples,
                seed = config.seed,
                weights = weights,
                timeLimitMs = HardBot.DEFAULT_APP_TIME_LIMIT_MS,
            )
        } else {
            null
        }

        return SimResult(
            config = config,
            seatWins = seatWins,
            botWins = botWins,
            seatStats = seatStats,
            botStats = botStats,
            avgTurns = totalTurns.toDouble() / config.games,
            avgCaptures = totalCaptures.toDouble() / config.games,
            elapsedMillis = elapsedMillis,
            gamesPerSec = gamesPerSec,
            invariantViolations = invariantViolations,
            maxTurnsExceeded = maxTurnsExceeded,
            firstViolations = firstViolations,
            symmetryCheck = symmetryCheck,
            hardSearchStats = aggregatedHardStats,
            hardLatencyReport = latencyReport,
        )
    }

    /**
     * Samples [samples] mid-game multi-choice `AwaitingMove` positions from seeded harness games
     * (`medium` playouts), warms up the JIT, and measures single-threaded `HardBot` latency.
     */
    fun benchmarkHardLatency(
        arms: Int = 4,
        seats: Int = 4,
        samples: Int = 500,
        seed: Long = 1L,
        weights: AiWeights = AiWeights.DEFAULT,
        timeLimitMs: Long = HardBot.DEFAULT_APP_TIME_LIMIT_MS,
    ): HardLatencyReport {
        val board = BoardSpec(arms)
        val seatArms = defaultSeatArms(arms, seats)
        val rules = RulesConfig()
        val sampledPositions = ArrayList<GameSnapshot>(samples)
        val samplerRng = BotRng(seed xor -0x29a7b892e31b1a47L)

        var gameIdx = 0
        while (sampledPositions.size < samples) {
            val dice = SplitMix64Dice(deriveGameDiceSeed(seed xor 0x517CC1B727220A95L, gameIdx))
            val engine = LudoEngine(board, seatArms, rules, dice, startingSeat = gameIdx % seats)
            val bots = Array(seats) { s ->
                createBot(AiTier.MEDIUM, BotRng(deriveBotSeed(seed xor 0x517CC1B727220A95L, gameIdx, s)), weights)
            }
            var turns = 1
            var rollsInTurn = 0
            while (engine.phase != GamePhase.GameOver && sampledPositions.size < samples && turns < 10_000) {
                if (engine.phase == GamePhase.AwaitingRoll) {
                    rollsInTurn++
                    val events = engine.roll()
                    for (e in events) {
                        if (e is GameEvent.TurnPassed) {
                            turns++
                            rollsInTurn = 0
                        }
                    }
                    if (rollsInTurn >= 10_000) break
                } else {
                    val snap = engine.snapshot()
                    val dedup = Evaluator.deduplicateMovesBySteps(snap.legalMoves, snap.tokenSteps)
                    if (turns in 15..280 && dedup.size >= 2 && samplerRng.nextInt(4) == 0) {
                        sampledPositions.add(snap)
                    }
                    val move = bots[snap.currentSeat].chooseMove(snap, snap.pendingRoll!!, snap.legalMoves)
                    val events = engine.play(move)
                    for (e in events) {
                        if (e is GameEvent.TurnPassed) {
                            turns++
                            rollsInTurn = 0
                        }
                    }
                }
            }
            gameIdx++
        }

        val hard = HardBot(weights = weights, timeLimitMs = timeLimitMs)
        // Warmup JIT
        val warmupCount = minOf(50, sampledPositions.size)
        for (i in 0 until warmupCount) {
            val s = sampledPositions[i]
            hard.chooseMove(s, s.pendingRoll!!, s.legalMoves)
        }
        hard.resetStats()

        val latenciesNanos = LongArray(sampledPositions.size)
        for (i in sampledPositions.indices) {
            val s = sampledPositions[i]
            val t0 = System.nanoTime()
            hard.chooseMove(s, s.pendingRoll!!, s.legalMoves)
            latenciesNanos[i] = System.nanoTime() - t0
        }
        latenciesNanos.sort()

        fun percentileMs(p: Double): Double {
            val idx = ((latenciesNanos.size - 1) * p).toInt().coerceIn(0, latenciesNanos.lastIndex)
            return latenciesNanos[idx] / 1_000_000.0
        }

        return HardLatencyReport(
            samples = latenciesNanos.size,
            p50Ms = percentileMs(0.50),
            p95Ms = percentileMs(0.95),
            p99Ms = percentileMs(0.99),
            maxMs = latenciesNanos.last() / 1_000_000.0,
            searchStats = hard.stats(),
        )
    }

    private fun runSingleGame(
        config: SimConfig,
        board: BoardSpec,
        seatArms: List<Int>,
        rules: RulesConfig,
        weights: AiWeights,
        gameIndex: Int,
    ): GameOutcome {
        val botShift = if (config.rotateSeats) gameIndex % config.seats else 0
        val startingSeat = if (config.rotateSeats) {
            (gameIndex + gameIndex / config.seats) % config.seats
        } else {
            0
        }

        val seatToBotSlot = IntArray(config.seats) { seat ->
            (seat - botShift + config.seats) % config.seats
        }
        val seatBots = Array(config.seats) { seat ->
            val botSlot = seatToBotSlot[seat]
            createBot(config.bots[botSlot], deriveBotSeed(config.seed, gameIndex, seat), weights)
        }

        val dice = SplitMix64Dice(deriveGameDiceSeed(config.seed, gameIndex))
        val engine = LudoEngine(
            board = board,
            seatArms = seatArms,
            rules = rules,
            dice = dice,
            startingSeat = startingSeat,
        )

        var turns = 1
        var rollsInCurrentTurn = 0
        var gameCaptures = 0
        var winnerSeat = -1
        var exceeded = false
        val violations = if (config.assertInvariants) ArrayList<String>(4) else emptyList()
        var prevSnap = if (config.assertInvariants) engine.snapshot() else null

        while (engine.phase != GamePhase.GameOver) {
            if (turns >= config.maxTurns || rollsInCurrentTurn >= config.maxTurns) {
                exceeded = true
                if (config.assertInvariants) {
                    (violations as MutableList) +=
                        "Game $gameIndex: I7 exceeded maxTurns=${config.maxTurns} (turns=$turns)"
                }
                break
            }

            val isRoll = engine.phase == GamePhase.AwaitingRoll
            val events = if (isRoll) {
                rollsInCurrentTurn++
                engine.roll()
            } else {
                val snap = prevSnap ?: engine.snapshot()
                val roll = snap.pendingRoll ?: error("Null pendingRoll in AwaitingMove")
                val move = seatBots[snap.currentSeat].chooseMove(snap, roll, snap.legalMoves)
                engine.play(move)
            }

            for (e in events) {
                when (e) {
                    is GameEvent.TokenCaptured -> gameCaptures++
                    is GameEvent.TurnPassed -> {
                        turns++
                        rollsInCurrentTurn = 0
                    }
                    is GameEvent.GameOver -> winnerSeat = e.winnerSeat
                    else -> Unit
                }
            }

            if (config.assertInvariants) {
                val currSnap = engine.snapshot()
                val stepViolations = InvariantChecker.checkTransition(
                    prev = prevSnap!!,
                    curr = currSnap,
                    events = events,
                    turns = turns,
                    maxTurns = config.maxTurns,
                    isRollAction = isRoll,
                )
                val vList = violations as MutableList
                for (v in stepViolations) {
                    if (vList.size < 10) {
                        vList += "Game $gameIndex: $v"
                    }
                }
                prevSnap = currSnap
            }

            if (engine.phase != GamePhase.GameOver && turns >= config.maxTurns) {
                exceeded = true
                break
            }
        }

        var totalDec = 0L
        var searchedDec = 0L
        var nodeCap = 0L
        var timeCap = 0L
        var leaves = 0L
        var maxLeaves = 0
        var maxBonus = 0
        for (bot in seatBots) {
            if (bot is HardBot) {
                val hs = bot.stats()
                totalDec += hs.totalDecisions
                searchedDec += hs.searchedDecisions
                nodeCap += hs.nodeCapHits
                timeCap += hs.timeCapHits
                leaves += hs.totalLeavesEvaluated
                if (hs.maxLeavesInDecision > maxLeaves) maxLeaves = hs.maxLeavesInDecision
                if (hs.maxBonusDepthSeen > maxBonus) maxBonus = hs.maxBonusDepthSeen
            }
        }

        return GameOutcome(
            winnerSeat = winnerSeat,
            winnerBotSlot = if (winnerSeat >= 0) seatToBotSlot[winnerSeat] else -1,
            turns = turns,
            captures = gameCaptures,
            maxTurnsExceeded = exceeded,
            violations = violations,
            hardStats = HardSearchStats(
                totalDecisions = totalDec,
                searchedDecisions = searchedDec,
                nodeCapHits = nodeCap,
                timeCapHits = timeCap,
                totalLeavesEvaluated = leaves,
                maxLeavesInDecision = maxLeaves,
                maxBonusDepthSeen = maxBonus,
            ),
        )
    }

    internal fun deriveGameDiceSeed(runSeed: Long, gameIndex: Int): Long {
        val mixer = SplitMix64(runSeed xor (gameIndex.toLong() * -0x61c8864680b583ebL))
        return mixer.nextLong()
    }

    internal fun deriveBotSeed(runSeed: Long, gameIndex: Int, seat: Int): Long {
        val mixer = SplitMix64(
            runSeed xor
                (gameIndex.toLong() * -0x40a7b892e31b1a47L) xor
                ((seat + 1).toLong() * -0x6b2fb644ecceee15L),
        )
        return mixer.nextLong()
    }
}
