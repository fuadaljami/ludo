package ludo.sim

import ludo.ai.Bot
import ludo.ai.BotRng
import ludo.ai.GreedyBot
import ludo.ai.RandomBot
import ludo.engine.BoardSpec
import ludo.engine.GameEvent
import ludo.engine.GamePhase
import ludo.engine.LudoEngine
import ludo.engine.RulesConfig
import ludo.engine.SplitMix64
import ludo.engine.SplitMix64Dice
import ludo.engine.defaultSeatArms
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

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
) {
    init {
        require(games >= 1) { "--games must be >= 1, got $games" }
        require(arms == 4 || arms == 5) { "--arms must be 4 or 5, got $arms" }
        require(seats in 2..arms) { "--seats must be in 2..$arms, got $seats" }
        require(bots.size == seats) { "--bots count (${bots.size}) must match --seats ($seats)" }
        require(maxTurns >= 1) { "--max-turns must be >= 1, got $maxTurns" }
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
) {
    val passed: Boolean
        get() = invariantViolations == 0 &&
            maxTurnsExceeded == 0 &&
            (!config.assertSymmetry || (symmetryCheck?.passed == true))
}

/**
 * Executes deterministic, reproducible Ludo bot-vs-bot simulations.
 */
object SimulationRunner {

    fun createBot(name: String, seed: Long): Bot = when (name.lowercase()) {
        "random" -> RandomBot(BotRng(seed))
        "greedy" -> GreedyBot()
        else -> throw IllegalArgumentException("Unsupported bot '$name'. Supported M2 bots: random, greedy")
    }

    fun validateBotNames(bots: List<String>) {
        for (name in bots) {
            when (name.lowercase()) {
                "random", "greedy" -> Unit
                else -> throw IllegalArgumentException("Unsupported bot '$name'. Supported M2 bots: random, greedy")
            }
        }
    }

    fun run(config: SimConfig): SimResult {
        validateBotNames(config.bots)
        val board = BoardSpec(config.arms)
        val seatArms = defaultSeatArms(config.arms, config.seats)
        val rules = RulesConfig()

        val seatWins = IntArray(config.seats)
        val botWins = IntArray(config.seats)
        var totalTurns = 0L
        var totalCaptures = 0L
        var invariantViolations = 0
        var maxTurnsExceeded = 0
        val firstViolations = ArrayList<String>(10)

        fun recordViolation(msg: String) {
            invariantViolations++
            if (firstViolations.size < 10) {
                firstViolations += msg
            }
        }

        val startNanos = System.nanoTime()

        for (gameIndex in 0 until config.games) {
            val botShift = if (config.rotateSeats) gameIndex % config.seats else 0
            val startingSeat = if (config.rotateSeats) {
                (gameIndex + gameIndex / config.seats) % config.seats
            } else {
                0
            }

            // seatToBotSlot[seat] = which entry in config.bots occupies this seat
            val seatToBotSlot = IntArray(config.seats) { seat ->
                (seat - botShift + config.seats) % config.seats
            }
            val seatBots = Array(config.seats) { seat ->
                val botSlot = seatToBotSlot[seat]
                createBot(config.bots[botSlot], deriveBotSeed(config.seed, gameIndex, seat))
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
            var prevSnap = if (config.assertInvariants) engine.snapshot() else null

            while (engine.phase != GamePhase.GameOver) {
                if (turns >= config.maxTurns || rollsInCurrentTurn >= config.maxTurns) {
                    maxTurnsExceeded++
                    if (config.assertInvariants) {
                        recordViolation("Game $gameIndex: I7 exceeded maxTurns=${config.maxTurns} (turns=$turns)")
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
                    for (v in stepViolations) {
                        recordViolation("Game $gameIndex: $v")
                    }
                    prevSnap = currSnap
                }

                if (engine.phase != GamePhase.GameOver && turns >= config.maxTurns) {
                    maxTurnsExceeded++
                    break
                }
            }

            if (winnerSeat >= 0) {
                seatWins[winnerSeat]++
                botWins[seatToBotSlot[winnerSeat]]++
            }
            totalTurns += turns
            totalCaptures += gameCaptures
        }

        val elapsedNanos = System.nanoTime() - startNanos
        val elapsedMillis = elapsedNanos / 1_000_000L
        val elapsedSec = max(1e-9, elapsedNanos / 1_000_000_000.0)
        val gamesPerSec = config.games / elapsedSec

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
