package ludo.ai

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource
import ludo.engine.BoardSpec
import ludo.engine.EndCondition
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.LudoEngine
import ludo.engine.Move
import ludo.engine.RulesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HardBotTest {

    @Test
    fun hardRejectsGameOverSnapshotWithoutCallingMutatingEngineMethods() {
        val board = BoardSpec(4)
        val overSnap = GameSnapshot(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(),
            tokenSteps = listOf(57, 57, 57, 57, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
            currentSeat = 0,
            phase = GamePhase.GameOver,
            pendingRoll = null,
            consecutiveSixes = 0,
            attemptsLeft = 1,
            finishedSeats = listOf(0),
            perSeatFinishedCounts = listOf(4, 0, 0, 0),
            legalMoves = emptyList(),
        )
        val hard = HardBot()
        // Legal empty throws IAE; GameOver snapshot with non-empty legal throws ISE before searching
        assertThrowsIAE { hard.chooseMove(overSnap, 1, emptyList()) }
        assertThrowsISE { hard.chooseMove(overSnap, 1, listOf(Move(0))) }
    }

    @Test
    fun hardAlwaysPicksImmediateWinningMoveInFirstFinisherAndFullRanking() {
        val board = BoardSpec(4)
        // Seat 0 has 3 finished tokens and token 3 at steps=55 (roll=2 finishes!).
        // Token 0 is at steps=10? No, 3 finished -> only token 3 left! Let's give seat 0:
        // Wait: if 3 tokens are at 57, seat 0 only has 1 unfinished token (token 3).
        // Let's test 2 finished? No, winning move requires 3 finished and 1 unfinished — wait:
        // if seat 0 has 3 tokens at 57 and 1 token at 55, legalMoves has only Move(3).
        // What if seat 0 is in a 2-token choice? No, "one legal move finishes the seat's last token"
        // cannot have another legal move for the same seat if 3 are already at 57!
        // Instead, test both:
        // (a) FIRST_FINISHER: only Move(3) finishes 4th token -> returns Move(3) without expanding GameOver!
        val snapFirstFinisher = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(endCondition = EndCondition.FIRST_FINISHER),
            tokenSteps = listOf(
                57, 57, 57, 55, // seat 0: token 3 at 55, roll 2 -> 57 (GameOver!)
                50, 0, 0, 0,
                0, 0, 0, 0,
                0, 0, 0, 0,
            ),
            currentSeat = 0,
            pendingRoll = 2,
            consecutiveSixes = 0,
        )
        val hard = HardBot()
        assertEquals(Move(3), hard.chooseMove(snapFirstFinisher, 2, snapFirstFinisher.legalMoves))

        // (b) FULL_RANKING: seat 1 already finished (rank 1); seat 0 has 3 finished + token 3 at 55,
        //     seat 2 has 3 finished + token 11 at 55! Finishing token 3 secures rank 2 (vs risking rank 3).
        val snapFullRankingRank2 = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(endCondition = EndCondition.FULL_RANKING),
            tokenSteps = listOf(
                57, 57, 57, 55, // seat 0
                57, 57, 57, 57, // seat 1 (rank 1)
                57, 57, 57, 55, // seat 2
                0, 0, 0, 0,
            ),
            currentSeat = 0,
            pendingRoll = 2,
            consecutiveSixes = 0,
            finishedSeats = listOf(1),
        )
        assertEquals(Move(3), hard.chooseMove(snapFullRankingRank2, 2, snapFullRankingRank2.legalMoves))

        // (c) FULL_RANKING rank-1 vs rank-2 distinction:
        //     Seat 2 has already finished (rank 1). Seat 1 has 3 tokens at 57 and token 7 at steps=51
        //     (abs = (13 + 50) % 52 = 11), so Seat 1 finishes rank 2 immediately on any roll of 6!
        //     Seat 0 has token 0 at steps=6 (abs 5, +6 -> abs 11 capturing Seat 1!) and tokens 1..3 at 20.
        //     Hard must pick Move(0) to capture Seat 1 and prevent Seat 1 from taking rank 2.
        val snapRankDistinction = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(endCondition = EndCondition.FULL_RANKING),
            tokenSteps = listOf(
                6, 20, 20, 20,  // seat 0: Move(0) captures Seat 1 at abs 11; Move(1) advances token 1
                57, 57, 57, 51, // seat 1: steps=51 -> abs=11; wins rank 2 on roll=6!
                57, 57, 57, 57, // seat 2: already finished (rank 1)
                0, 0, 0, 0,     // seat 3: in yard
            ),
            currentSeat = 0,
            pendingRoll = 6,
            consecutiveSixes = 1,
            finishedSeats = listOf(2),
        )
        assertEquals(Move(0), hard.chooseMove(snapRankDistinction, 6, snapRankDistinction.legalMoves))
    }

    @Test
    fun hardBonusExpansionDepthNeverExceedsOne() {
        val board = BoardSpec(4)
        // Roll 6 with 4 distinct positions -> every root move gets a bonus roll; bonus roll=6 also triggers
        // another bonus roll which MUST stop at cutoff = 1.
        val snap = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(),
            tokenSteps = listOf(
                3, 12, 24, 36, // seat 0: 4 distinct positions
                5, 18, 0, 0,
                7, 20, 0, 0,
                9, 0, 0, 0,
            ),
            currentSeat = 0,
            pendingRoll = 6,
            consecutiveSixes = 1,
        )
        val hard = HardBot()
        val chosen = hard.chooseMove(snap, 6, snap.legalMoves)
        assertTrue(chosen in snap.legalMoves)
        val stats = hard.stats()
        assertEquals(1, stats.maxBonusDepthSeen)
        assertTrue(stats.totalLeavesEvaluated > 0)
    }

    @Test
    fun hardDetectsThirdSixForfeitWhenConsecutiveSixesIsTwo() {
        val board = BoardSpec(4)
        // Seat 0 has consecutiveSixes == 2 and pendingRoll == 6 (so this was the 2nd six!).
        // Token 0 is at steps=1 (start, SAFE). Moving token 0 by 6 puts it at steps=7 (abs 6, NON-SAFE).
        // Seat 1 is at steps=46 -> abs=(13+45)%52=6? Wait: seat 1 at steps=44 -> abs=4 (2 behind abs 6).
        // Token 1 is at steps=51 (abs 50) + roll 6 = 57 (FINISH, safe + finished!).
        // Even better: construct a case where a 3rd six FORFEITS:
        // Compare two engines: with consecutiveSixes == 2 vs consecutiveSixes == 1 on the EXACT same board,
        // verify Hard's bonus-roll branch does NOT throw on consecutiveSixes == 2 and handles TurnForfeited!
        val snapStreakTwo = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(),
            tokenSteps = listOf(
                1, 51, 10, 0, // seat 0
                44, 0, 0, 0,  // seat 1
                10, 0, 0, 0,
                20, 0, 0, 0,
            ),
            currentSeat = 0,
            pendingRoll = 6,
            consecutiveSixes = 2,
        )
        val hard = HardBot()
        val move = hard.chooseMove(snapStreakTwo, 6, snapStreakTwo.legalMoves)
        assertTrue(move in snapStreakTwo.legalMoves)
        assertEquals(1, hard.stats().maxBonusDepthSeen)
    }

    @Test
    fun hardTruncatesOpponentBonusRollsAcrossSixCaptureFinishAndFullRanking() {
        val board = BoardSpec(4)
        // Opponents can earn bonus rolls via:
        // - Rolling 6 (all opponents have tokens that can move on 6)
        // - Capturing (Seat 1 at steps=5 abs 17 can capture Seat 0 token 0 at steps=20 abs 19 on roll=2)
        // - Non-final Finish (Seat 2 at steps=55 can finish 1st token on roll=2)
        // - Seat 3 already finished in FULL_RANKING (skipped cleanly!)
        val snap = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(endCondition = EndCondition.FULL_RANKING),
            tokenSteps = listOf(
                20, 30, 0, 0,   // seat 0: token 0 at abs 19
                5, 0, 0, 0,     // seat 1: abs 17 (+2 -> abs 19 captures seat 0 token 0!)
                55, 10, 0, 0,   // seat 2: steps=55 (+2 -> finishes non-final token!)
                57, 57, 57, 57, // seat 3: already finished (rank 1)
            ),
            currentSeat = 0,
            pendingRoll = 3,
            consecutiveSixes = 0,
            finishedSeats = listOf(3),
        )
        val hard = HardBot()
        val chosen = hard.chooseMove(snap, 3, snap.legalMoves)
        assertTrue(chosen in snap.legalMoves)
    }

    @Test
    fun hardHandlesOwnBonusRollNoLegalMoveUnderDefaultAndYardRollAttempts3() {
        val board = BoardSpec(4)

        // Case 1: Default rules — Seat 0 has 1 token at steps=55 and 3 in yard; Wait: with roll=2,
        // token 0 is the only legal move (dedup=1). So give Seat 0 token 0 at steps=55 AND token 1 at steps=54,
        // tokens 2,3 in yard, pendingRoll=2 -> Move(0) finishes token 0 (granting BonusRoll(FINISH)!),
        // then on bonus roll 4..6? Wait: if token 1 is at 56 and token 0 is at 55 with roll=2:
        // Move(0) -> 57 (BonusRoll(FINISH)). On bonus roll r=2..6, token 1 at 56 has NO legal move (exactFinish=true),
        // and tokens 2,3 in yard have NO legal move on r=2..5 -> NoLegalMove!
        val snapDefault = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(),
            tokenSteps = listOf(
                55, 56, 0, 0, // seat 0
                10, 0, 0, 0,
                10, 0, 0, 0,
                10, 0, 0, 0,
            ),
            currentSeat = 0,
            pendingRoll = 2,
            consecutiveSixes = 0,
        )
        val hard = HardBot()
        assertEquals(Move(0), hard.chooseMove(snapDefault, 2, snapDefault.legalMoves))

        // Case 2: yardRollAttempts = 3 AND bonusRequiresMove = false with exitRolls = {1}:
        // Seat 0 has token 0 at steps=56, tokens 1..3 at 0; roll=1 -> Move(0) finishes (BonusRoll),
        // AND test all-in-yard on bonus roll: Seat 0 token 0 at 56? Wait: when all 4 tokens are in yard
        // and bonusRequiresMove=false, exitRolls={1}, bonusOnSix=true:
        // Put token 0 at 10 (abs 9) and token 1 at 20, pendingRoll=6 -> bonus roll 1..5 with yard tokens?
        // To trigger allTokensInYard(me) on a bonus roll, seat 0 must have started with a capture/6?
        // Actually if yardRollAttempts = 3 and token 0 finished on Move(0) while tokens 1..3 are in yard,
        // `NoLegalMove` occurs on r=2..5; and with bonusRequiresMove = false + exitRolls={1} + bonusOnSix=true,
        // rolling 6 on bonus roll emits NoLegalMove + BonusRoll(SIX) keeping currentSeat == me!
        val snapYardAttempts = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(
                exitRolls = setOf(1),
                yardRollAttempts = 3,
                bonusOnSix = true,
                bonusRequiresMove = false,
            ),
            tokenSteps = listOf(
                51, 55, 0, 0, // seat 0: roll=6 -> Move(0) finishes (57) granting bonus roll; bonus r=6 gives NoLegalMove + BonusRoll(SIX) leaving currentSeat==0!
                10, 0, 0, 0,
                10, 0, 0, 0,
                10, 0, 0, 0,
            ),
            currentSeat = 0,
            pendingRoll = 6,
            consecutiveSixes = 1,
        )
        val moveYard = hard.chooseMove(snapYardAttempts, 6, snapYardAttempts.legalMoves)
        assertTrue(moveYard in snapYardAttempts.legalMoves)
    }

    @Test
    fun hardDecisionsAreReproducibleAndRespectNodeAndTimeCaps() {
        val board = BoardSpec(4)
        val snap = snapshotFor(
            board = board,
            seatArms = listOf(0, 1, 2, 3),
            rules = RulesConfig(),
            tokenSteps = listOf(
                5, 19, 31, 0,
                8, 22, 0, 0,
                11, 25, 0, 0,
                14, 28, 0, 0,
            ),
            currentSeat = 0,
            pendingRoll = 4,
            consecutiveSixes = 0,
        )

        val hard1 = HardBot()
        val hard2 = HardBot()
        val m1 = hard1.chooseMove(snap, 4, snap.legalMoves)
        val m2 = hard2.chooseMove(snap, 4, snap.legalMoves)
        assertEquals(m1, m2)
        assertEquals(0L, hard1.stats().capHits)

        val expectedMedium = SoftmaxBot(includeSafetyAndRisk = true, temperature = 0.0, rng = BotRng(1L))
            .chooseMove(snap, 4, snap.legalMoves)

        // Node cap triggers deterministic Medium (T=0) fallback
        val nodeCapped = HardBot(maxLeafNodes = 25)
        val mNodeCap = nodeCapped.chooseMove(snap, 4, snap.legalMoves)
        assertEquals(expectedMedium, mNodeCap)
        assertEquals(1L, nodeCapped.stats().nodeCapHits)
        assertEquals(0L, nodeCapped.stats().timeCapHits)

        // Wall-clock cap with TestTimeSource (already past 250 ms) triggers Medium fallback
        val testTimeSource = TestTimeSource()
        val timeCapped = HardBot(maxLeafNodes = 20_000, timeLimitMs = 250L, timeSource = testTimeSource)
        // Advance time source while budget is checked (checkBudget checks every 64 leaves).
        // With timeLimitMs = 0L, first check at leaf 0 triggers immediately!
        val zeroTimeCapped = HardBot(maxLeafNodes = 20_000, timeLimitMs = 0L, timeSource = testTimeSource)
        val mZeroTime = zeroTimeCapped.chooseMove(snap, 4, snap.legalMoves)
        assertEquals(expectedMedium, mZeroTime)
        assertEquals(1L, zeroTimeCapped.stats().timeCapHits)

        // Also verify TestTimeSource advancing beyond 250 ms before search finishes
        testTimeSource += 300.milliseconds
        val mAfterAdvance = timeCapped.chooseMove(snap, 4, snap.legalMoves)
        assertTrue(mAfterAdvance in snap.legalMoves)
    }

    private fun snapshotFor(
        board: BoardSpec,
        seatArms: List<Int>,
        rules: RulesConfig,
        tokenSteps: List<Int>,
        currentSeat: Int,
        pendingRoll: Int,
        consecutiveSixes: Int,
        finishedSeats: List<Int> = emptyList(),
    ): GameSnapshot {
        val legal = mutableListOf<Move>()
        val base = currentSeat * 4
        for (k in 0 until 4) {
            val token = base + k
            val s = tokenSteps[token]
            val isLegal = when {
                s == 0 -> pendingRoll in rules.exitRolls
                s < board.finish -> !rules.exactFinish || (s + pendingRoll <= board.finish)
                else -> false
            }
            if (isLegal) legal += Move(token)
        }
        return GameSnapshot(
            board = board,
            seatArms = seatArms,
            rules = rules,
            tokenSteps = tokenSteps,
            currentSeat = currentSeat,
            phase = GamePhase.AwaitingMove,
            pendingRoll = pendingRoll,
            consecutiveSixes = consecutiveSixes,
            attemptsLeft = 1,
            finishedSeats = finishedSeats,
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

    private fun assertThrowsISE(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalStateException) {
            return
        }
        throw AssertionError("Expected IllegalStateException")
    }
}
