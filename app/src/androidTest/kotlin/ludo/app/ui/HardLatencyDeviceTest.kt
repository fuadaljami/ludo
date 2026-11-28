package ludo.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import ludo.ai.AiTier
import ludo.ai.AiWeights
import ludo.ai.BotRng
import ludo.ai.Evaluator
import ludo.ai.HardBot
import ludo.ai.createBot
import ludo.engine.BoardSpec
import ludo.engine.GameEvent
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.LudoEngine
import ludo.engine.RulesConfig
import ludo.engine.SplitMix64Dice
import ludo.engine.defaultSeatArms
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device HardBot latency check (Spec Section 8.5 & 11 M4):
 * asserts p99 <= 300 ms and bounded cap-hit rate on sampled mid-game positions.
 */
@RunWith(AndroidJUnit4::class)
class HardLatencyDeviceTest {

    @Test
    fun hardBotMidGameLatencyAndCapHitRateWithinBudget() {
        val board = BoardSpec(4)
        val seatArms = defaultSeatArms(4, 4)
        val rules = RulesConfig()
        val samples = ArrayList<GameSnapshot>(120)
        val samplerRng = BotRng(2026L)

        var gameIdx = 0
        while (samples.size < 120) {
            val dice = SplitMix64Dice(10_000L + gameIdx)
            val engine = LudoEngine(board, seatArms, rules, dice, startingSeat = gameIdx % 4)
            val bots = Array(4) { s -> createBot(AiTier.MEDIUM, BotRng(50_000L + gameIdx * 4 + s)) }
            var turns = 1
            while (engine.phase != GamePhase.GameOver && samples.size < 120 && turns < 500) {
                if (engine.phase == GamePhase.AwaitingRoll) {
                    val events = engine.roll()
                    for (e in events) {
                        if (e is GameEvent.TurnPassed) turns++
                    }
                } else {
                    val snap = engine.snapshot()
                    val dedup = Evaluator.deduplicateMovesBySteps(snap.legalMoves, snap.tokenSteps)
                    if (turns in 15..250 && dedup.size >= 2 && samplerRng.nextInt(4) == 0) {
                        samples.add(snap)
                    }
                    val move = bots[snap.currentSeat].chooseMove(snap, snap.pendingRoll!!, snap.legalMoves)
                    val events = engine.play(move)
                    for (e in events) {
                        if (e is GameEvent.TurnPassed) turns++
                    }
                }
            }
            gameIdx++
        }

        val hard = HardBot(
            weights = AiWeights.DEFAULT,
            maxLeafNodes = HardBot.DEFAULT_MAX_LEAF_NODES,
            timeLimitMs = HardBot.DEFAULT_APP_TIME_LIMIT_MS,
        )
        // Warmup ART JIT
        repeat(minOf(20, samples.size)) { i ->
            val s = samples[i]
            hard.chooseMove(s, s.pendingRoll!!, s.legalMoves)
        }
        hard.resetStats()

        val latenciesNs = LongArray(samples.size)
        for (i in samples.indices) {
            val s = samples[i]
            val t0 = System.nanoTime()
            hard.chooseMove(s, s.pendingRoll!!, s.legalMoves)
            latenciesNs[i] = System.nanoTime() - t0
        }
        latenciesNs.sort()

        val p99Ms = latenciesNs[((latenciesNs.size - 1) * 0.99).toInt()] / 1_000_000.0
        val stats = hard.stats()
        assertTrue("Expected p99 <= 300.0 ms on device, got $p99Ms ms", p99Ms <= 300.0)
        assertTrue(
            "Expected bounded capHitRate <= 5%, got ${stats.capHitRate * 100.0}%",
            stats.capHitRate <= 0.05,
        )
    }
}
