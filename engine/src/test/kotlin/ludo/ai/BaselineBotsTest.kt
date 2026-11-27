package ludo.ai

import ludo.engine.BoardSpec
import ludo.engine.DiceSource
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.LudoEngine
import ludo.engine.Move
import ludo.engine.RulesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaselineBotsTest {

    @Test
    fun botRngSaveAndRestoreProducesIdenticalStream() {
        val rng = BotRng(999L)
        repeat(25) { rng.nextInt(6) }
        val savedState = rng.state

        val restored = BotRng(savedState)
        val seqOrig = List(50) { rng.nextInt(7) to rng.nextDouble() }
        val seqRest = List(50) { restored.nextInt(7) to restored.nextDouble() }
        assertEquals(seqOrig, seqRest)
    }

    @Test
    fun botRngNextIntCoversAllBucketsInRange() {
        val rng = BotRng(1234L)
        val counts = IntArray(4)
        repeat(4_000) {
            val v = rng.nextInt(4)
            assertTrue(v in 0..3)
            counts[v]++
        }
        assertTrue(counts.all { it > 800 })
        assertEquals(0, rng.nextInt(1))
    }

    @Test
    fun randomBotSelectsFromLegalMovesReproducibly() {
        val engine = LudoEngine(
            board = BoardSpec(4),
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(),
            dice = ScriptedDice(6),
        )
        engine.roll()
        val snap = engine.snapshot()

        val bot1 = RandomBot(BotRng(77L))
        val bot2 = RandomBot(BotRng(77L))
        val picks1 = List(20) { bot1.chooseMove(snap, 6, snap.legalMoves) }
        val picks2 = List(20) { bot2.chooseMove(snap, 6, snap.legalMoves) }

        assertEquals(picks1, picks2)
        assertTrue(picks1.all { it in snap.legalMoves })
        assertEquals(4, picks1.toSet().size)
    }

    @Test
    fun greedyBotPrioritizesCaptureOverFinishOverExitOverAdvanceLead() {
        val board = BoardSpec(4)
        val greedy = GreedyBot()

        // Case 1: Capture (token 0 at steps=5 + roll=6 -> abs 10, capturing seat 1 at abs 10)
        // beats Finish (token 1 at steps=51 + roll=6 = 57), Exit (token 2 at 0), and Advance (token 3 at 20).
        val snapCaptureBeatsAll = snapshotFor(
            board = board,
            tokenSteps = listOf(
                5, 51, 0, 20, // seat 0
                50, 0, 0, 0,  // seat 1: steps=50 -> abs = (13 + 50 - 1) % 52 = 62? Wait: 62%52=10!
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            pendingRoll = 6,
            consecutiveSixes = 1,
        )
        assertEquals(
            Move(0),
            greedy.chooseMove(snapCaptureBeatsAll, 6, snapCaptureBeatsAll.legalMoves),
        )

        // Case 2: Finish (token 1 at steps=51 + 6 = 57) beats Exit (token 2 at 0) and Advance (token 3 at 20)
        val snapFinishBeatsExitAndAdvance = snapshotFor(
            board = board,
            tokenSteps = listOf(
                0, 51, 0, 20, // seat 0
                0, 0, 0, 0,
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            pendingRoll = 6,
            consecutiveSixes = 1,
        )
        assertEquals(
            Move(1),
            greedy.chooseMove(snapFinishBeatsExitAndAdvance, 6, snapFinishBeatsExitAndAdvance.legalMoves),
        )

        // Case 3: Exit (token 2 at 0) beats Advance (token 0 at 10, token 3 at 30)
        val snapExitBeatsAdvance = snapshotFor(
            board = board,
            tokenSteps = listOf(
                10, 57, 0, 30, // seat 0
                0, 0, 0, 0,
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            pendingRoll = 6,
            consecutiveSixes = 1,
        )
        assertEquals(
            Move(2),
            greedy.chooseMove(snapExitBeatsAdvance, 6, snapExitBeatsAdvance.legalMoves),
        )

        // Case 4: Advance lead token (token 3 at 30 > token 0 at 10)
        val snapLeadAdvance = snapshotFor(
            board = board,
            tokenSteps = listOf(
                10, 57, 0, 30, // seat 0
                0, 0, 0, 0,
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            pendingRoll = 3,
            consecutiveSixes = 0,
        )
        assertEquals(
            Move(3),
            greedy.chooseMove(snapLeadAdvance, 3, snapLeadAdvance.legalMoves),
        )
    }

    @Test
    fun greedyBotDoesNotTreatSafeSquareAsCapture() {
        val board = BoardSpec(4)
        val greedy = GreedyBot()
        // Token 0 at steps=6 + roll=3 = 9 -> abs 8 (STAR safe square!). Seat 1 sits on abs 8 (steps=48 -> (13+47)%52=8).
        // Token 3 at steps=30 is the lead token, so Greedy must advance token 3 instead of landing on safe square 8.
        val snap = snapshotFor(
            board = board,
            tokenSteps = listOf(
                6, 0, 0, 30, // seat 0
                48, 0, 0, 0, // seat 1 at abs 8
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            pendingRoll = 3,
            consecutiveSixes = 0,
        )
        assertEquals(Move(3), greedy.chooseMove(snap, 3, snap.legalMoves))
    }

    private fun snapshotFor(
        board: BoardSpec,
        tokenSteps: List<Int>,
        pendingRoll: Int,
        consecutiveSixes: Int,
    ): GameSnapshot {
        val seatArms = listOf(0, 1, 2, 3)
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
            perSeatFinishedCounts = listOf(
                tokenSteps.subList(0, 4).count { it == board.finish },
                tokenSteps.subList(4, 8).count { it == board.finish },
                tokenSteps.subList(8, 12).count { it == board.finish },
                tokenSteps.subList(12, 16).count { it == board.finish },
            ),
            legalMoves = legal,
        )
    }

    private class ScriptedDice(private vararg val rolls: Int) : DiceSource {
        private var idx = 0
        override fun nextRoll(): Int = rolls[idx++]
    }
}
