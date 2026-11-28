package ludo.ai

import kotlin.math.abs
import kotlin.math.exp
import ludo.engine.BoardSpec
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.LudoEngine
import ludo.engine.Move
import ludo.engine.RulesConfig
import ludo.engine.defaultSeatArms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EvaluatorAndBotsTest {

    @Test
    fun chooseMoveRejectsEmptyLegalMovesForAllTiers() {
        val snap = snapshotFor(
            board = BoardSpec(4),
            seatArms = listOf(0, 1, 2, 3),
            tokenSteps = List(16) { 0 },
            pendingRoll = 6,
            consecutiveSixes = 1,
        )
        val easy = createBot(AiTier.EASY, BotRng(1L))
        val medium = createBot(AiTier.MEDIUM, BotRng(1L))
        val hard = createBot(AiTier.HARD, BotRng(1L))

        assertThrowsIAE { easy.chooseMove(snap, 6, emptyList()) }
        assertThrowsIAE { medium.chooseMove(snap, 6, emptyList()) }
        assertThrowsIAE { hard.chooseMove(snap, 6, emptyList()) }
    }

    @Test
    fun exactPHitMatchesBruteForceEnumerationAcrossEdgeCases() {
        val board4 = BoardSpec(4)

        // 1. Yard, safe squares (start=1, star=9), home column (52..56), and finish (57) -> P_hit == 0
        val safeSnap = snapshotFor(
            board = board4,
            seatArms = listOf(0, 1, 2, 3),
            tokenSteps = listOf(
                0, 1, 9, 53, // seat 0: yard, start, star, home
                40, 41, 42, 43, // seat 1: all around seat 0's start/star
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            pendingRoll = 2,
            consecutiveSixes = 0,
        )
        assertEquals(0.0, Evaluator.computeHitProbability(safeSnap, 0, 0), 1e-12)
        assertEquals(0.0, Evaluator.computeHitProbability(safeSnap, 0, 1), 1e-12)
        assertEquals(0.0, Evaluator.computeHitProbability(safeSnap, 0, 9), 1e-12)
        assertEquals(0.0, Evaluator.computeHitProbability(safeSnap, 0, 53), 1e-12)

        // 2. Seat 0 token at steps=18 (abs 17, non-safe):
        //    - Seat 1 (start 13): two stacked tokens at steps=2 -> abs 14 (dist 3 -> 1 roll: r=3, NOT 2/6!)
        //    - Seat 2 (start 26): tokens at steps=40 (abs 13) -> dist 4 (r=4) and steps=43 (abs 16) -> dist 1 (r=1) -> 2 rolls
        //    - Seat 3 (start 39): token at steps=49 (abs 35 -> out of range), and token at steps=29 (abs 15 -> dist 2, r=2)
        //      Wait: check seat 3 steps=49: abs=(39+48)%52=35; what if seat 3 token is at steps=50 (abs=(39+49)%52=36)?
        //    Expected P_hit = 1 - (1 - 1/6) * (1 - 2/6) * (1 - 1/6) = 1 - (5/6)*(4/6)*(5/6) = 1 - 100/216 = 116/216
        val multiThreatSnap = snapshotFor(
            board = board4,
            seatArms = listOf(0, 1, 2, 3),
            tokenSteps = listOf(
                18, 0, 0, 0, // seat 0 at abs 17
                2, 2, 0, 0, // seat 1: stacked at abs 14 (dist 3)
                40, 43, 0, 0, // seat 2: abs 13 (dist 4) & abs 16 (dist 1)
                29, 0, 0, 0, // seat 3: abs (39+29-1)%52 = 15 (dist 2)
            ),
            pendingRoll = 1,
            consecutiveSixes = 0,
        )
        val expectedMulti = 1.0 - (5.0 / 6.0) * (4.0 / 6.0) * (5.0 / 6.0)
        assertEquals(expectedMulti, Evaluator.computeHitProbability(multiThreatSnap, 0, 18), 1e-12)
        assertEquals(bruteForcePHit(multiThreatSnap, 0, 18), Evaluator.computeHitProbability(multiThreatSnap, 0, 18), 1e-12)

        // 3. Opponent near home-column turn CANNOT wrap into home-excluded loop square!
        //    Seat 0 at steps=2 (abs 1, non-safe).
        //    Seat 1 (start 13) at steps=50 has abs=(13+50-1)%52=10; +3 would be abs 13, +4 would be abs 14.
        //    Even closer: seat 1 at steps=51 (abs=(13+50)%52=11); dist to abs 1 is 42. What about seat 1 attacking abs 12?
        //    Seat 0 at steps=13 (abs 12, non-safe). Seat 1 at steps=50 has abs=10 (dist 2 -> steps=52 = homeFirst! Turns home!).
        val homeTurnSnap = snapshotFor(
            board = board4,
            seatArms = listOf(0, 1, 2, 3),
            tokenSteps = listOf(
                13, 0, 0, 0, // seat 0 at abs 12
                50, 0, 0, 0, // seat 1 at steps=50 (abs 10): +2 enters homeFirst=52, cannot hit abs 12!
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            pendingRoll = 1,
            consecutiveSixes = 0,
        )
        assertEquals(0.0, Evaluator.computeHitProbability(homeTurnSnap, 0, 13), 1e-12)
        assertEquals(bruteForcePHit(homeTurnSnap, 0, 13), Evaluator.computeHitProbability(homeTurnSnap, 0, 13), 1e-12)

        // 4. 5-arm wrap-around danger check
        val board5 = BoardSpec(5)
        val snap5 = snapshotFor(
            board = board5,
            seatArms = defaultSeatArms(5, 5), // 0, 1, 2, 3, 4
            tokenSteps = listOf(
                4, 0, 0, 0, // seat 0 at abs 3 (non-safe)
                14, 0, 0, 0, // seat 4 (start 52): steps=14 -> abs=(52+13)%65=0, wait steps=15 -> abs 1 (dist 2!)
                0, 0, 0, 0,
                0, 0, 0, 0,
                15, 0, 0, 0,
            ),
            pendingRoll = 1,
            consecutiveSixes = 0,
        )
        assertEquals(1.0 / 6.0, Evaluator.computeHitProbability(snap5, 0, 4), 1e-12)
        assertEquals(bruteForcePHit(snap5, 0, 4), Evaluator.computeHitProbability(snap5, 0, 4), 1e-12)
    }

    @Test
    fun easyIgnoresSafetyAndRiskWhileMediumIncludesThem() {
        val board = BoardSpec(4)
        // Seat 0 has:
        //  - token 0 at steps=7 (abs 6) + roll 2 -> steps=9 (abs 8 = STAR safe square!)
        //  - token 1 at steps=15 (abs 14) + roll 2 -> steps=17 (abs 16 = exposed non-safe, seat 1 at abs 15 -> 1/6 threat)
        // Because Easy ignores safety and risk, both moves only gain +2 progress (equal score!).
        // Medium sees +10 safe square for token 0 AND risk penalty for token 1, strongly preferring token 0.
        val snap = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            tokenSteps = listOf(
                7, 15, 0, 0, // seat 0
                3, 0, 0, 0, // seat 1 at abs (13+2)=15 (1 behind abs 16!)
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            pendingRoll = 2,
            consecutiveSixes = 0,
        )

        val afterToken0 = snap.copy(tokenSteps = listOf(9, 15, 0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        val afterToken1 = snap.copy(tokenSteps = listOf(7, 17, 0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))

        // Easy evaluator scores both positions equally (ignores safety/risk)
        assertEquals(
            Evaluator.evaluate(afterToken0, 0, includeSafetyAndRisk = false),
            Evaluator.evaluate(afterToken1, 0, includeSafetyAndRisk = false),
            1e-9,
        )

        // Medium evaluator strictly prefers the safe square over the threatened square
        assertTrue(
            Evaluator.evaluate(afterToken0, 0, includeSafetyAndRisk = true) >
                Evaluator.evaluate(afterToken1, 0, includeSafetyAndRisk = true) + 10.0,
        )

        // Greedy-like deterministic Medium (T=0) always picks token 0
        val mediumZeroT = SoftmaxBot(includeSafetyAndRisk = true, temperature = 0.0, rng = BotRng(1L))
        assertEquals(Move(0), mediumZeroT.chooseMove(snap, 2, snap.legalMoves))
    }

    @Test
    fun deduplicationBreaksTiesByLowestTokenAndPreventsSoftmaxOverweighting() {
        val board = BoardSpec(4)
        // Reverse order legal list with stacked tokens at steps=10 (tokens 1 and 3) and token 2 at steps=20.
        val snap = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            tokenSteps = listOf(0, 10, 20, 10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            pendingRoll = 3,
            consecutiveSixes = 0,
        )
        val reversedLegal = listOf(Move(3), Move(2), Move(1))
        val dedup = Evaluator.deduplicateMovesBySteps(reversedLegal, snap.tokenSteps)
        assertEquals(listOf(Move(1), Move(2)), dedup)

        // Verify Softmax does not pick Move(3) and does not double-weight steps=10
        val temp = 10.0
        val weights = AiWeights.DEFAULT
        val after1 = snap.copy(tokenSteps = listOf(0, 13, 20, 10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        val after2 = snap.copy(tokenSteps = listOf(0, 10, 23, 10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        val s1 = Evaluator.evaluate(after1, 0, weights, includeSafetyAndRisk = false)
        val s2 = Evaluator.evaluate(after2, 0, weights, includeSafetyAndRisk = false)
        val p1Expected = exp(s1 / temp) / (exp(s1 / temp) + exp(s2 / temp))

        val bot = SoftmaxBot(includeSafetyAndRisk = false, temperature = temp, rng = BotRng(42L), weights = weights)
        var picked1 = 0
        val trials = 4_000
        repeat(trials) {
            val chosen = bot.chooseMove(snap, 3, reversedLegal)
            assertFalse("Duplicate token Move(3) must never be selected", chosen == Move(3))
            if (chosen == Move(1)) picked1++
        }
        val empiricalP1 = picked1.toDouble() / trials.toDouble()
        assertTrue(
            "Expected empirical P(Move(1)) ~= $p1Expected (not 2x weighted), got $empiricalP1",
            abs(empiricalP1 - p1Expected) < 0.03,
        )
    }

    private fun bruteForcePHit(snap: GameSnapshot, seat: Int, steps: Int): Double {
        val board = snap.board
        val absSq = board.absIndex(board.start(snap.seatArms[seat]), steps)
        if (board.isSafe(absSq)) return 0.0
        var survive = 1.0
        for (opp in snap.seatArms.indices) {
            if (opp == seat) continue
            var hits = 0
            for (r in 1..6) {
                // Simulate opponent playing each of its legal moves with roll r on a copy
                val copySnap = snap.copy(
                    currentSeat = opp,
                    phase = GamePhase.AwaitingRoll,
                    pendingRoll = null,
                    consecutiveSixes = 0,
                    attemptsLeft = 1,
                )
                val engine = LudoEngine.fromSnapshotForSearch(copySnap)
                engine.rollWith(r)
                val moves = engine.legalMoves()
                var canHit = false
                for (m in moves) {
                    val sim = engine.newSearchCopy()
                    sim.play(m)
                    val sAfter = sim.snapshot().tokenSteps[m.token]
                    if (sAfter in 1..board.mainLast && board.absIndex(board.start(snap.seatArms[opp]), sAfter) == absSq) {
                        canHit = true
                        break
                    }
                }
                if (canHit) hits++
            }
            survive *= (1.0 - hits / 6.0)
        }
        return 1.0 - survive
    }

    private fun snapshotFor(
        board: BoardSpec,
        seatArms: List<Int>,
        tokenSteps: List<Int>,
        pendingRoll: Int,
        consecutiveSixes: Int,
    ): GameSnapshot {
        val rules = RulesConfig()
        val legal = mutableListOf<Move>()
        for (k in 0 until 4) {
            val s = tokenSteps[k]
            val isLegal = when {
                s == 0 -> pendingRoll in rules.exitRolls
                s < board.finish -> s + pendingRoll <= board.finish
                else -> false
            }
            if (isLegal) legal += Move(k)
        }
        return GameSnapshot(
            board = board,
            seatArms = seatArms,
            rules = rules,
            tokenSteps = tokenSteps,
            currentSeat = 0,
            phase = GamePhase.AwaitingMove,
            pendingRoll = pendingRoll,
            consecutiveSixes = consecutiveSixes,
            attemptsLeft = 1,
            finishedSeats = emptyList(),
            perSeatFinishedCounts = List(seatArms.size) { seat ->
                tokenSteps.subList(seat * 4, seat * 4 + 4).count { it == board.finish }
            },
            legalMoves = legal,
        )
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
