package ludo.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden scenarios 1 through 23 (including 18a-18f) from Section 12 of docs/SPEC.md.
 */
class GoldenScenariosTest {

    private fun engineWithState(
        arms: Int = 4,
        seatArms: List<Int> = defaultSeatArms(arms, arms),
        rules: RulesConfig = RulesConfig(),
        tokenSteps: IntArray = IntArray(4 * seatArms.size),
        currentSeat: Int = 0,
        phase: GamePhase = GamePhase.AwaitingRoll,
        pendingRoll: Int? = null,
        consecutiveSixes: Int = 0,
        attemptsLeft: Int = rules.yardRollAttempts,
        finishedSeats: IntArray = IntArray(0),
        diceState: Long = 12345L,
    ): LudoEngine = LudoEngine.restore(
        SaveState(
            arms = arms,
            seatArms = seatArms.toIntArray(),
            rules = rules,
            tokenSteps = tokenSteps,
            currentSeat = currentSeat,
            phase = phase,
            pendingRoll = pendingRoll,
            consecutiveSixes = consecutiveSixes,
            attemptsLeft = attemptsLeft,
            finishedSeats = finishedSeats,
            diceState = diceState,
        ),
    )

    @Test
    fun scenario01_yardTokenRoll6LeavesYardAndEarnsBonus() {
        val engine = engineWithState()
        val rollEvents = engine.rollWith(6)
        assertEquals(listOf(GameEvent.DiceRolled(0, 6)), rollEvents)
        assertEquals(GamePhase.AwaitingMove, engine.phase)
        assertEquals(listOf(Move(0), Move(1), Move(2), Move(3)), engine.legalMoves())

        val playEvents = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenLeftYard(0),
                GameEvent.BonusRoll(0, BonusReason.SIX),
            ),
            playEvents,
        )
        val snap = engine.snapshot()
        assertEquals(1, snap.tokenSteps[0])
        assertEquals(0, engine.board.absIndex(engine.board.start(0), snap.tokenSteps[0]))
        assertEquals(0, snap.currentSeat)
        assertEquals(GamePhase.AwaitingRoll, snap.phase)
    }

    @Test
    fun scenario02_yardTokenRoll3NoLegalMovePassesTurn() {
        val engine = engineWithState()
        val events = engine.rollWith(3)
        assertEquals(
            listOf(
                GameEvent.DiceRolled(0, 3),
                GameEvent.NoLegalMove(0),
                GameEvent.TurnPassed(1),
            ),
            events,
        )
        assertEquals(1, engine.currentSeat)
        assertEquals(GamePhase.AwaitingRoll, engine.phase)
    }

    @Test
    fun scenario03_seat1WrapAroundFromAbs0ToAbs3() {
        val tokens = IntArray(16)
        tokens[4] = 40 // Seat 1 token 0: (13 + 40 - 1) % 52 = 0
        val engine = engineWithState(tokenSteps = tokens, currentSeat = 1)
        assertEquals(0, engine.board.absIndex(engine.board.start(1), 40))

        assertEquals(listOf(GameEvent.DiceRolled(1, 3)), engine.rollWith(3))
        val playEvents = engine.play(Move(4))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(4, 40, 43),
                GameEvent.TurnPassed(2),
            ),
            playEvents,
        )
        assertEquals(43, engine.snapshot().tokenSteps[4])
        assertEquals(3, engine.board.absIndex(engine.board.start(1), 43))
    }

    @Test
    fun scenario04_seat0EntersHomeColumnAtStep52() {
        val tokens = IntArray(16)
        tokens[0] = 51 // abs 50
        val engine = engineWithState(tokenSteps = tokens, currentSeat = 0)

        assertEquals(listOf(GameEvent.DiceRolled(0, 1)), engine.rollWith(1))
        val playEvents = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 51, 52),
                GameEvent.TurnPassed(1),
            ),
            playEvents,
        )
        assertEquals(52, engine.snapshot().tokenSteps[0])
    }

    @Test
    fun scenario05_tokenFinishesWithExactRollAndEarnsBonus() {
        val tokens = IntArray(16)
        tokens[0] = 55
        val engine = engineWithState(tokenSteps = tokens)

        assertEquals(listOf(GameEvent.DiceRolled(0, 2)), engine.rollWith(2))
        val playEvents = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 55, 57),
                GameEvent.TokenFinished(0),
                GameEvent.BonusRoll(0, BonusReason.FINISH),
            ),
            playEvents,
        )
        assertEquals(57, engine.snapshot().tokenSteps[0])
        assertEquals(0, engine.currentSeat)
        assertEquals(GamePhase.AwaitingRoll, engine.phase)
    }

    @Test
    fun scenario06_overshootIllegalWhenExactFinishTrue() {
        val tokens = IntArray(16)
        tokens[0] = 55
        tokens[1] = 10 // Keep another token movable so we can check legalMoves() directly too
        val engine = engineWithState(tokenSteps = tokens, rules = RulesConfig(exactFinish = true))

        engine.rollWith(3)
        assertEquals(listOf(Move(1)), engine.legalMoves())
        assertFalse(Move(0) in engine.legalMoves())

        // With only token 0 at 55, roll 3 gives NoLegalMove
        val soloTokens = IntArray(16)
        soloTokens[0] = 55
        val soloEngine = engineWithState(tokenSteps = soloTokens, rules = RulesConfig(exactFinish = true))
        assertEquals(
            listOf(
                GameEvent.DiceRolled(0, 3),
                GameEvent.NoLegalMove(0),
                GameEvent.TurnPassed(1),
            ),
            soloEngine.rollWith(3),
        )
    }

    @Test
    fun scenario07_overshootClampsToFinishWhenExactFinishFalse() {
        val tokens = IntArray(16)
        tokens[0] = 55
        val engine = engineWithState(tokenSteps = tokens, rules = RulesConfig(exactFinish = false))

        assertEquals(listOf(GameEvent.DiceRolled(0, 3)), engine.rollWith(3))
        assertEquals(listOf(Move(0)), engine.legalMoves())
        val playEvents = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 55, 57),
                GameEvent.TokenFinished(0),
                GameEvent.BonusRoll(0, BonusReason.FINISH),
            ),
            playEvents,
        )
        assertEquals(57, engine.snapshot().tokenSteps[0])
    }

    @Test
    fun scenario08_captureOnNonSafeSquareResetsVictimAndGrantsBonus() {
        val tokens = IntArray(16)
        tokens[0] = 1 // Seat 0 on abs 0
        tokens[4] = 45 // Seat 1 on (13 + 45 - 1) % 52 = 5
        val engine = engineWithState(tokenSteps = tokens, currentSeat = 0)

        assertEquals(listOf(GameEvent.DiceRolled(0, 5)), engine.rollWith(5))
        val playEvents = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 1, 6),
                GameEvent.TokenCaptured(victim = 4, by = 0, absSquare = 5),
                GameEvent.BonusRoll(0, BonusReason.CAPTURE),
            ),
            playEvents,
        )
        assertEquals(6, engine.snapshot().tokenSteps[0])
        assertEquals(0, engine.snapshot().tokenSteps[4])
        assertEquals(0, engine.currentSeat)
        assertEquals(GamePhase.AwaitingRoll, engine.phase)
    }

    @Test
    fun scenario09_starSafeSquareAllowsCoexistenceWithoutCapture() {
        val tokens = IntArray(16)
        tokens[0] = 4 // Seat 0 at abs 3
        tokens[4] = 48 // Seat 1 at (13 + 48 - 1) % 52 = 8 (star)
        val engine = engineWithState(tokenSteps = tokens, currentSeat = 0)

        engine.rollWith(5)
        val playEvents = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 4, 9),
                GameEvent.TurnPassed(1),
            ),
            playEvents,
        )
        assertEquals(9, engine.snapshot().tokenSteps[0])
        assertEquals(48, engine.snapshot().tokenSteps[4])
    }

    @Test
    fun scenario10_unusedArmStartSquareRemainsSafeInTwoSeatGame() {
        val seatArms = defaultSeatArms(4, 2) // [0, 2] -> starts at 0 and 26; arm 1 (start 13) unused
        assertEquals(listOf(0, 2), seatArms)
        val tokens = IntArray(8)
        tokens[0] = 10 // Seat 0 on abs 9
        tokens[4] = 40 // Seat 1 (start 26) on (26 + 40 - 1) % 52 = 13 (unused arm 1 start)
        val engine = engineWithState(arms = 4, seatArms = seatArms, tokenSteps = tokens, currentSeat = 0)

        engine.rollWith(4)
        val playEvents = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 10, 14),
                GameEvent.TurnPassed(1),
            ),
            playEvents,
        )
        assertEquals(14, engine.snapshot().tokenSteps[0])
        assertEquals(40, engine.snapshot().tokenSteps[4])
    }

    @Test
    fun scenario11_homeColumnTokensNeverCapturedAndNeverCountedInLoopOccupancy() {
        val tokens = IntArray(16)
        tokens[0] = 52 // Seat 0 in home column
        tokens[4] = 52 // Seat 1 in home column
        tokens[8] = 1 // Seat 2 at start 26
        val engine = engineWithState(tokenSteps = tokens, currentSeat = 0)

        engine.rollWith(2)
        val events = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 52, 54),
                GameEvent.TurnPassed(1),
            ),
            events,
        )
        assertEquals(54, engine.snapshot().tokenSteps[0])
        assertEquals(52, engine.snapshot().tokenSteps[4])
    }

    @Test
    fun scenario12_threeConsecutiveSixesForfeitTurnAndResetCounter() {
        val engine = engineWithState()

        engine.rollWith(6)
        engine.play(Move(0))
        assertEquals(1, engine.consecutiveSixes)

        engine.rollWith(6)
        engine.play(Move(0))
        assertEquals(2, engine.consecutiveSixes)

        val thirdRollEvents = engine.rollWith(6)
        assertEquals(
            listOf(
                GameEvent.DiceRolled(0, 6),
                GameEvent.TurnForfeited(0, ForfeitReason.THREE_SIXES),
                GameEvent.TurnPassed(1),
            ),
            thirdRollEvents,
        )
        assertEquals(1, engine.currentSeat)
        assertEquals(0, engine.consecutiveSixes)
        assertEquals(GamePhase.AwaitingRoll, engine.phase)
        assertNull(engine.pendingRoll)
        // Token 0 did not move on the forfeited 6
        assertEquals(7, engine.snapshot().tokenSteps[0])
    }

    @Test
    fun scenario13_sixThenThreeResetsConsecutiveSixes() {
        val engine = engineWithState()
        engine.rollWith(6)
        engine.play(Move(0))
        assertEquals(1, engine.consecutiveSixes)

        engine.rollWith(3)
        assertEquals(0, engine.consecutiveSixes)
        engine.play(Move(0))
        assertEquals(0, engine.consecutiveSixes)
        assertEquals(1, engine.currentSeat)
    }

    @Test
    fun scenario14_bonusRollChainCaptureThenSixThenFinish() {
        val tokens = IntArray(16)
        tokens[0] = 1 // abs 0 -> roll 5 -> abs 5 (captures token 4)
        tokens[1] = 55 // after 6 -> step 55 + 6? No, move token 2 by 6 then finish token 1 on roll 2
        tokens[2] = 10
        tokens[4] = 45 // Seat 1 at abs 5
        val engine = engineWithState(tokenSteps = tokens)

        // 1. Capture
        engine.rollWith(5)
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 1, 6),
                GameEvent.TokenCaptured(4, 0, 5),
                GameEvent.BonusRoll(0, BonusReason.CAPTURE),
            ),
            engine.play(Move(0)),
        )
        assertEquals(0, engine.currentSeat)

        // 2. Roll 6
        engine.rollWith(6)
        assertEquals(
            listOf(
                GameEvent.TokenMoved(2, 10, 16),
                GameEvent.BonusRoll(0, BonusReason.SIX),
            ),
            engine.play(Move(2)),
        )
        assertEquals(0, engine.currentSeat)

        // 3. Finish token 1
        engine.rollWith(2)
        assertEquals(
            listOf(
                GameEvent.TokenMoved(1, 55, 57),
                GameEvent.TokenFinished(1),
                GameEvent.BonusRoll(0, BonusReason.FINISH),
            ),
            engine.play(Move(1)),
        )
        assertEquals(0, engine.currentSeat)

        // 4. Normal roll ends turn
        engine.rollWith(1)
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 6, 7),
                GameEvent.TurnPassed(1),
            ),
            engine.play(Move(0)),
        )
        assertEquals(1, engine.currentSeat)
    }

    @Test
    fun scenario15_bonusRequiresMoveNoBonusWhenSixHasNoLegalMove() {
        val tokens = IntArray(16)
        tokens[0] = 57
        tokens[1] = 57
        tokens[2] = 57
        tokens[3] = 55
        val engine = engineWithState(
            tokenSteps = tokens,
            rules = RulesConfig(bonusRequiresMove = true, exactFinish = true),
        )

        val events = engine.rollWith(6)
        assertEquals(
            listOf(
                GameEvent.DiceRolled(0, 6),
                GameEvent.NoLegalMove(0),
                GameEvent.TurnPassed(1),
            ),
            events,
        )
        assertEquals(1, engine.currentSeat)
        assertEquals(0, engine.consecutiveSixes)
    }

    @Test
    fun scenario16_yardRollAttemptsThreeAllowsThreeRollsBeforePassingTurn() {
        val rules = RulesConfig(yardRollAttempts = 3)
        val engine = engineWithState(rules = rules)
        assertEquals(3, engine.attemptsLeft)

        assertEquals(listOf(GameEvent.DiceRolled(0, 3), GameEvent.NoLegalMove(0)), engine.rollWith(3))
        assertEquals(0, engine.currentSeat)
        assertEquals(2, engine.attemptsLeft)
        assertEquals(GamePhase.AwaitingRoll, engine.phase)

        assertEquals(listOf(GameEvent.DiceRolled(0, 4), GameEvent.NoLegalMove(0)), engine.rollWith(4))
        assertEquals(0, engine.currentSeat)
        assertEquals(1, engine.attemptsLeft)
        assertEquals(GamePhase.AwaitingRoll, engine.phase)

        assertEquals(
            listOf(GameEvent.DiceRolled(0, 2), GameEvent.NoLegalMove(0), GameEvent.TurnPassed(1)),
            engine.rollWith(2),
        )
        assertEquals(1, engine.currentSeat)
        assertEquals(3, engine.attemptsLeft)
        assertEquals(GamePhase.AwaitingRoll, engine.phase)
    }

    @Test
    fun scenario17_fourFinishedTokensTriggersSeatFinishedAndGameOver() {
        val tokens = IntArray(16)
        tokens[0] = 57
        tokens[1] = 57
        tokens[2] = 57
        tokens[3] = 55
        val engine = engineWithState(tokenSteps = tokens)

        engine.rollWith(2)
        val events = engine.play(Move(3))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(3, 55, 57),
                GameEvent.TokenFinished(3),
                GameEvent.SeatFinished(0, 1),
                GameEvent.GameOver(0),
            ),
            events,
        )
        assertEquals(GamePhase.GameOver, engine.phase)
        assertEquals(listOf(0), engine.snapshot().finishedSeats)
    }

    @Test
    fun scenario18a_turnWrapsFromLastSeatToSeat0() {
        val tokens = IntArray(16)
        tokens[12] = 10 // Seat 3 movable
        val engine = engineWithState(tokenSteps = tokens, currentSeat = 3)

        engine.rollWith(2)
        val events = engine.play(Move(12))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(12, 10, 12),
                GameEvent.TurnPassed(0),
            ),
            events,
        )
        assertEquals(0, engine.currentSeat)
    }

    @Test
    fun scenario18b_fullRankingSkipsFinishedSeatOnEveryTurnPass() {
        val tokens = IntArray(16)
        tokens[0] = 10
        tokens[4] = 57
        tokens[5] = 57
        tokens[6] = 57
        tokens[7] = 57 // Seat 1 already finished
        tokens[8] = 10
        val engine = engineWithState(
            rules = RulesConfig(endCondition = EndCondition.FULL_RANKING),
            tokenSteps = tokens,
            currentSeat = 0,
            finishedSeats = intArrayOf(1),
        )

        engine.rollWith(2)
        val events = engine.play(Move(0))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(0, 10, 12),
                GameEvent.TurnPassed(2),
            ),
            events,
        )
        assertEquals(2, engine.currentSeat)
    }

    @Test
    fun scenario18c_fullRankingFinishingMoveWithSixGrantsNoBonusAndPassesTurn() {
        val tokens = IntArray(16)
        tokens[0] = 57
        tokens[1] = 57
        tokens[2] = 57
        tokens[3] = 51 // +6 = 57 (FINISH) on a roll of 6
        val engine = engineWithState(
            rules = RulesConfig(endCondition = EndCondition.FULL_RANKING),
            tokenSteps = tokens,
            currentSeat = 0,
        )

        engine.rollWith(6)
        val events = engine.play(Move(3))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(3, 51, 57),
                GameEvent.TokenFinished(3),
                GameEvent.SeatFinished(0, 1),
                GameEvent.TurnPassed(1),
            ),
            events,
        )
        assertEquals(1, engine.currentSeat)
        assertEquals(0, engine.consecutiveSixes)
        assertEquals(listOf(0), engine.snapshot().finishedSeats)
    }

    @Test
    fun scenario18d_fullRankingAssignsLastRankToFinalRemainingSeatAndEndsGame() {
        val seatArms = defaultSeatArms(4, 3) // [0, 1, 3] -> 3 seats
        val tokens = IntArray(12)
        tokens[0] = 57; tokens[1] = 57; tokens[2] = 57; tokens[3] = 57 // Seat 0 finished (rank 1)
        tokens[4] = 57; tokens[5] = 57; tokens[6] = 57; tokens[7] = 55 // Seat 1 one step from finishing
        tokens[8] = 10 // Seat 2 still on board
        val engine = engineWithState(
            arms = 4,
            seatArms = seatArms,
            rules = RulesConfig(endCondition = EndCondition.FULL_RANKING),
            tokenSteps = tokens,
            currentSeat = 1,
            finishedSeats = intArrayOf(0),
        )

        engine.rollWith(2)
        val events = engine.play(Move(7))
        assertEquals(
            listOf(
                GameEvent.TokenMoved(7, 55, 57),
                GameEvent.TokenFinished(7),
                GameEvent.SeatFinished(1, 2),
                GameEvent.SeatFinished(2, 3),
                GameEvent.GameOver(0),
            ),
            events,
        )
        assertEquals(GamePhase.GameOver, engine.phase)
        assertEquals(listOf(0, 1, 2), engine.snapshot().finishedSeats)
    }

    @Test
    fun scenario18e_turnForfeitedAndNoLegalMoveResetAttemptsAndConsecutiveSixes() {
        val rules = RulesConfig(yardRollAttempts = 3)
        // Path 1: TurnForfeited
        val forfeitTokens = IntArray(16)
        forfeitTokens[0] = 10
        val forfeitEngine = engineWithState(
            rules = rules,
            tokenSteps = forfeitTokens,
            consecutiveSixes = 2,
            attemptsLeft = 1,
        )
        val forfeitEvents = forfeitEngine.rollWith(6)
        assertEquals(
            listOf(
                GameEvent.DiceRolled(0, 6),
                GameEvent.TurnForfeited(0, ForfeitReason.THREE_SIXES),
                GameEvent.TurnPassed(1),
            ),
            forfeitEvents,
        )
        assertEquals(1, forfeitEngine.currentSeat)
        assertEquals(0, forfeitEngine.consecutiveSixes)
        assertEquals(3, forfeitEngine.attemptsLeft)

        // Path 2: NoLegalMove with attemptsLeft == 1
        val noMoveEngine = engineWithState(
            rules = rules,
            consecutiveSixes = 1,
            attemptsLeft = 1,
        )
        val noMoveEvents = noMoveEngine.rollWith(4)
        assertEquals(
            listOf(
                GameEvent.DiceRolled(0, 4),
                GameEvent.NoLegalMove(0),
                GameEvent.TurnPassed(1),
            ),
            noMoveEvents,
        )
        assertEquals(1, noMoveEngine.currentSeat)
        assertEquals(0, noMoveEngine.consecutiveSixes)
        assertEquals(3, noMoveEngine.attemptsLeft)
    }

    @Test
    fun scenario18f_bonusRequiresMoveFalseGrantsBonusOnSixWithNoLegalMove() {
        val tokens = IntArray(16)
        tokens[0] = 57
        tokens[1] = 57
        tokens[2] = 57
        tokens[3] = 55
        val engine = engineWithState(
            tokenSteps = tokens,
            rules = RulesConfig(bonusRequiresMove = false, exactFinish = true),
        )

        val events = engine.rollWith(6)
        assertEquals(
            listOf(
                GameEvent.DiceRolled(0, 6),
                GameEvent.NoLegalMove(0),
                GameEvent.BonusRoll(0, BonusReason.SIX),
            ),
            events,
        )
        assertEquals(0, engine.currentSeat)
        assertEquals(GamePhase.AwaitingRoll, engine.phase)
        assertNull(engine.pendingRoll)
        assertEquals(1, engine.consecutiveSixes)
    }

    @Test
    fun scenario19_twoOwnTokensOnSameSquareDoNotBlockAndMoveIndependently() {
        val tokens = IntArray(16)
        tokens[0] = 5
        tokens[1] = 5
        val engine = engineWithState(tokenSteps = tokens)

        engine.rollWith(3)
        assertEquals(listOf(Move(0), Move(1)), engine.legalMoves())
        engine.play(Move(0))
        assertEquals(8, engine.snapshot().tokenSteps[0])
        assertEquals(5, engine.snapshot().tokenSteps[1])
    }

    @Test
    fun scenario20_fiveArmConstantsAndWrapAround() {
        val board = BoardSpec(5)
        assertEquals(65, board.loop)
        assertEquals(64, board.mainLast)
        assertEquals(65, board.homeFirst)
        assertEquals(69, board.homeLast)
        assertEquals(70, board.finish)
        assertEquals(listOf(0, 13, 26, 39, 52), (0 until 5).map { board.start(it) })
        assertEquals(listOf(8, 21, 34, 47, 60), (0 until 5).map { board.star(it) })
        assertEquals(0, board.absIndex(board.start(4), 14))
    }

    @Test
    fun scenario21_determinismIdenticalEventSequenceAcrossRuns() {
        fun playFullDeterministicGame(seed: Long): List<GameEvent> {
            val board = BoardSpec(4)
            val engine = LudoEngine(board, defaultSeatArms(4, 4), RulesConfig(), SplitMix64Dice(seed))
            val allEvents = mutableListOf<GameEvent>()
            var steps = 0
            while (engine.phase != GamePhase.GameOver && steps < 20_000) {
                if (engine.phase == GamePhase.AwaitingRoll) {
                    allEvents += engine.roll()
                } else {
                    val move = engine.legalMoves().first()
                    allEvents += engine.play(move)
                }
                steps++
            }
            assertEquals(GamePhase.GameOver, engine.phase)
            return allEvents
        }

        val run1 = playFullDeterministicGame(seed = 20261127L)
        val run2 = playFullDeterministicGame(seed = 20261127L)
        assertEquals(run1, run2)
        assertTrue(run1.isNotEmpty())
    }

    @Test
    fun scenario22_saveAndRestoreMidTurnPendingRollMatchesUninterruptedGame() {
        val board = BoardSpec(4)
        val engine = LudoEngine(board, defaultSeatArms(4, 4), RulesConfig(), SplitMix64Dice(9999L))

        // Advance until mid-game AwaitingMove with non-zero tokens and pending roll
        var saved: SaveState? = null
        var actions = 0
        while (actions < 500) {
            if (engine.phase == GamePhase.AwaitingRoll) {
                engine.roll()
            } else {
                if (actions > 40 && engine.phase == GamePhase.AwaitingMove) {
                    saved = engine.save()
                    break
                }
                engine.play(engine.legalMoves().first())
            }
            actions++
        }
        val state = requireNotNull(saved) { "Expected to reach mid-game AwaitingMove state" }
        val restored = LudoEngine.restore(state)

        assertEquals(engine.snapshot(), restored.snapshot())

        val origTail = mutableListOf<GameEvent>()
        val restTail = mutableListOf<GameEvent>()
        var tailSteps = 0
        while (engine.phase != GamePhase.GameOver && tailSteps < 10_000) {
            if (engine.phase == GamePhase.AwaitingRoll) {
                origTail += engine.roll()
                restTail += restored.roll()
            } else {
                val m1 = engine.legalMoves().first()
                val m2 = restored.legalMoves().first()
                assertEquals(m1, m2)
                origTail += engine.play(m1)
                restTail += restored.play(m2)
            }
            tailSteps++
        }
        assertEquals(GamePhase.GameOver, engine.phase)
        assertEquals(origTail, restTail)
        assertEquals(engine.snapshot(), restored.snapshot())
    }

    @Test
    fun scenario23_eventReplayReproducesTokenArrayOnEveryTransition() {
        for (arms in listOf(4, 5)) {
            val board = BoardSpec(arms)
            val engine = LudoEngine(
                board = board,
                seatArms = defaultSeatArms(arms, arms),
                rules = RulesConfig(),
                dice = SplitMix64Dice(77L + arms),
            )
            var replayedTokens = engine.snapshot().tokenSteps.toIntArray()
            var steps = 0
            while (engine.phase != GamePhase.GameOver && steps < 20_000) {
                val events = if (engine.phase == GamePhase.AwaitingRoll) {
                    engine.roll()
                } else {
                    engine.play(engine.legalMoves().last())
                }
                for (event in events) {
                    when (event) {
                        is GameEvent.TokenLeftYard -> replayedTokens[event.token] = 1
                        is GameEvent.TokenMoved -> {
                            assertEquals(event.fromSteps, replayedTokens[event.token])
                            replayedTokens[event.token] = event.toSteps
                        }
                        is GameEvent.TokenCaptured -> replayedTokens[event.victim] = 0
                        else -> Unit
                    }
                }
                assertEquals(engine.snapshot().tokenSteps, replayedTokens.toList())
                steps++
            }
            assertEquals(GamePhase.GameOver, engine.phase)
        }
    }
}
