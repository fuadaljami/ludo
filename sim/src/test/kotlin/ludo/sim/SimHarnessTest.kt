package ludo.sim

import ludo.engine.BoardSpec
import ludo.engine.GameEvent
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.Move
import ludo.engine.RulesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimHarnessTest {

    @Test
    fun parseArgsParsesAllSupportedFlags() {
        val cfg = parseArgs(
            arrayOf(
                "--games", "500",
                "--arms=5",
                "--seats", "3",
                "--bots", "easy,medium,hard",
                "--seed", "42",
                "--rotate-seats",
                "--assert-invariants",
                "--assert-symmetry",
                "--max-turns", "2500",
                "--threads", "2",
                "--benchmark-hard-samples", "25",
            ),
        )
        assertEquals(500, cfg.games)
        assertEquals(5, cfg.arms)
        assertEquals(3, cfg.seats)
        assertEquals(listOf("easy", "medium", "hard"), cfg.bots)
        assertEquals(42L, cfg.seed)
        assertTrue(cfg.rotateSeats)
        assertTrue(cfg.assertInvariants)
        assertTrue(cfg.assertSymmetry)
        assertEquals(2500, cfg.maxTurns)
        assertEquals(2, cfg.threads)
        assertEquals(25, cfg.benchmarkHardSamples)
    }

    @Test
    fun aiTiersAreDeterministicAcrossThreadCountsAndRespectInvariants() {
        val singleCfg = SimConfig(
            games = 24,
            arms = 4,
            seats = 4,
            bots = listOf("hard", "medium", "easy", "greedy"),
            seed = 77L,
            rotateSeats = true,
            assertInvariants = true,
            threads = 1,
        )
        val multiCfg = singleCfg.copy(threads = 4)
        val r1 = SimulationRunner.run(singleCfg)
        val r2 = SimulationRunner.run(multiCfg)

        assertTrue(r1.passed)
        assertEquals(0, r1.invariantViolations)
        assertEquals(r1.seatWins.toList(), r2.seatWins.toList())
        assertEquals(r1.botWins.toList(), r2.botWins.toList())
        assertEquals(r1.avgTurns, r2.avgTurns, 1e-9)
        assertEquals(r1.avgCaptures, r2.avgCaptures, 1e-9)
        assertEquals(r1.hardSearchStats, r2.hardSearchStats)
    }

    @Test
    fun parseArgsRejectsInvalidInputs() {
        assertThrowsIAE { parseArgs(arrayOf("--games", "10")) } // missing --bots
        assertThrowsIAE { parseArgs(arrayOf("--arms", "4", "--seats", "4", "--bots", "greedy,random")) }
        assertThrowsIAE { parseArgs(arrayOf("--arms", "4", "--seats", "2", "--bots", "unknown,greedy")) }
        assertThrowsIAE { parseArgs(arrayOf("--arms", "4", "--seats", "5", "--bots", "greedy,greedy,greedy,greedy,greedy")) }
        assertThrowsIAE { parseArgs(arrayOf("--bots", "greedy,greedy,greedy,greedy", "--bogus")) }
    }

    @Test
    fun simulationIsDeterministicAndGreedyBeatsRandom() {
        val cfg = SimConfig(
            games = 200,
            arms = 4,
            seats = 4,
            bots = listOf("greedy", "random", "random", "random"),
            seed = 123L,
            rotateSeats = true,
            assertInvariants = true,
            maxTurns = 10_000,
        )
        val run1 = SimulationRunner.run(cfg)
        val run2 = SimulationRunner.run(cfg)

        assertTrue(run1.passed)
        assertEquals(0, run1.invariantViolations)
        assertEquals(0, run1.maxTurnsExceeded)
        assertEquals(run1.seatWins.toList(), run2.seatWins.toList())
        assertEquals(run1.botWins.toList(), run2.botWins.toList())
        assertEquals(run1.avgTurns, run2.avgTurns, 1e-9)
        assertEquals(run1.avgCaptures, run2.avgCaptures, 1e-9)

        // Greedy should win well above 25% against 3 random bots
        assertTrue(
            "Expected greedy win rate > 0.40, got ${run1.botStats[0].rate}",
            run1.botStats[0].rate > 0.40,
        )
    }

    @Test
    fun maxTurnsExceededFailsSimulation() {
        val cfg = SimConfig(
            games = 5,
            arms = 4,
            seats = 4,
            bots = listOf("greedy", "greedy", "greedy", "greedy"),
            seed = 1L,
            rotateSeats = false,
            assertInvariants = true,
            maxTurns = 5,
        )
        val res = SimulationRunner.run(cfg)
        assertFalse(res.passed)
        assertTrue(res.maxTurnsExceeded > 0)
        assertTrue(res.invariantViolations > 0)
    }

    @Test
    fun invariantCheckerDetectsEveryInvariantViolation() {
        val board = BoardSpec(4)
        val base = GameSnapshot(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(),
            tokenSteps = List(16) { 0 },
            currentSeat = 0,
            phase = GamePhase.AwaitingMove,
            pendingRoll = 6,
            consecutiveSixes = 1,
            attemptsLeft = 1,
            finishedSeats = emptyList(),
            perSeatFinishedCounts = listOf(0, 0, 0, 0),
            legalMoves = listOf(Move(0)),
        )

        // I1: out-of-range steps
        val v1 = InvariantChecker.checkTransition(
            prev = base,
            curr = base.copy(tokenSteps = List(16) { if (it == 0) 58 else 0 }),
            events = listOf(GameEvent.TokenMoved(0, 0, 58)),
            turns = 1,
            maxTurns = 100,
            isRollAction = false,
        )
        assertTrue(v1.any { it.startsWith("I1:") })

        // I2: two seats sharing non-safe loop square (abs 5)
        val v2 = InvariantChecker.checkTransition(
            prev = base.copy(tokenSteps = List(16) { if (it == 4) 45 else 0 }),
            curr = base.copy(tokenSteps = List(16) { if (it == 0) 6 else if (it == 4) 45 else 0 }),
            events = listOf(GameEvent.TokenMoved(0, 0, 6)),
            turns = 1,
            maxTurns = 100,
            isRollAction = false,
        )
        assertTrue(v2.any { it.startsWith("I2:") })

        // I3 & I4 & I8: finished token decreases
        val prevFinished = base.copy(tokenSteps = List(16) { if (it == 0) 57 else 0 })
        val v3 = InvariantChecker.checkTransition(
            prev = prevFinished,
            curr = base,
            events = emptyList(),
            turns = 1,
            maxTurns = 100,
            isRollAction = false,
        )
        assertTrue(v3.any { it.startsWith("I3:") })
        assertTrue(v3.any { it.startsWith("I4:") })
        assertTrue(v3.any { it.startsWith("I8:") })

        // I5: consecutiveSixes > 2
        val v5 = InvariantChecker.checkTransition(
            prev = base.copy(phase = GamePhase.AwaitingRoll, pendingRoll = null),
            curr = base.copy(phase = GamePhase.AwaitingRoll, pendingRoll = null, consecutiveSixes = 3),
            events = listOf(GameEvent.DiceRolled(0, 6)),
            turns = 1,
            maxTurns = 100,
            isRollAction = true,
        )
        assertTrue(v5.any { it.startsWith("I5:") })

        // I6: event replay mismatch
        val v6 = InvariantChecker.checkTransition(
            prev = base,
            curr = base.copy(tokenSteps = List(16) { if (it == 0) 1 else 0 }),
            events = emptyList(),
            turns = 1,
            maxTurns = 100,
            isRollAction = false,
        )
        assertTrue(v6.any { it.startsWith("I6:") })

        // I7: maxTurns reached without GameOver
        val v7 = InvariantChecker.checkTransition(
            prev = base,
            curr = base,
            events = emptyList(),
            turns = 100,
            maxTurns = 100,
            isRollAction = false,
        )
        assertTrue(v7.any { it.startsWith("I7:") })

        // I9: finished seat acts or action invoked on GameOver
        val v9 = InvariantChecker.checkTransition(
            prev = base.copy(phase = GamePhase.GameOver, finishedSeats = listOf(0)),
            curr = base,
            events = listOf(GameEvent.DiceRolled(0, 3)),
            turns = 1,
            maxTurns = 100,
            isRollAction = true,
        )
        assertTrue(v9.any { it.startsWith("I9:") })
    }

    private fun assertThrowsIAE(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected IllegalArgumentException")
    }
}
