package ludo.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Tests for SaveState invariant validation on restore(), GameSnapshot fields/immutability,
 * search buffer copying (newSearchCopy, copyInto, fromSnapshotForSearch), and forcePassTurnForSearch.
 */
class SaveRestoreAndSearchTest {

    private fun validBaseSave(): SaveState = SaveState(
        arms = 4,
        seatArms = intArrayOf(0, 1, 2, 3),
        rules = RulesConfig(),
        tokenSteps = IntArray(16),
        currentSeat = 0,
        phase = GamePhase.AwaitingRoll,
        pendingRoll = null,
        consecutiveSixes = 0,
        attemptsLeft = 1,
        finishedSeats = IntArray(0),
        diceState = 100L,
    )

    @Test
    fun restoreRejectsInvalidInvariants() {
        // Bad arms
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(arms = 3)) }
        // Wrong seat count / duplicate / out-of-range arm
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(seatArms = intArrayOf(0), tokenSteps = IntArray(4))) }
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(seatArms = intArrayOf(0, 0, 2, 3))) }
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(seatArms = intArrayOf(0, 1, 2, 4))) }
        // Wrong tokenSteps size or out-of-range steps
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(tokenSteps = IntArray(12))) }
        assertThrowsIAE {
            val bad = IntArray(16).apply { this[0] = -1 }
            LudoEngine.restore(validBaseSave().copy(tokenSteps = bad))
        }
        assertThrowsIAE {
            val bad = IntArray(16).apply { this[0] = 58 }
            LudoEngine.restore(validBaseSave().copy(tokenSteps = bad))
        }
        // Invariant I2: two seats sharing a non-safe loop square (abs 5)
        assertThrowsIAE {
            val bad = IntArray(16).apply {
                this[0] = 6 // seat 0 abs 5
                this[4] = 45 // seat 1 abs 5
            }
            LudoEngine.restore(validBaseSave().copy(tokenSteps = bad))
        }
        // Invariant I5: consecutiveSixes > 2 when FORFEIT_TURN
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(consecutiveSixes = 3)) }
        // attemptsLeft out of 1..yardRollAttempts
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(attemptsLeft = 0)) }
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(attemptsLeft = 2)) }
        // AwaitingRoll with non-null pendingRoll
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(pendingRoll = 6)) }
        // AwaitingMove with null pendingRoll, invalid pendingRoll, or no legal move
        assertThrowsIAE { LudoEngine.restore(validBaseSave().copy(phase = GamePhase.AwaitingMove, pendingRoll = null)) }
        assertThrowsIAE {
            LudoEngine.restore(validBaseSave().copy(phase = GamePhase.AwaitingMove, pendingRoll = 3, consecutiveSixes = 0))
        }
        assertThrowsIAE {
            LudoEngine.restore(validBaseSave().copy(phase = GamePhase.AwaitingMove, pendingRoll = 6, consecutiveSixes = 0))
        }
        // Finished seat mismatches / currentSeat is finished
        assertThrowsIAE {
            LudoEngine.restore(validBaseSave().copy(finishedSeats = intArrayOf(1)))
        }
        assertThrowsIAE {
            val tokens = IntArray(16).apply {
                this[4] = 57; this[5] = 57; this[6] = 57; this[7] = 57
            }
            LudoEngine.restore(
                validBaseSave().copy(
                    rules = RulesConfig(endCondition = EndCondition.FULL_RANKING),
                    tokenSteps = tokens,
                    finishedSeats = intArrayOf(1),
                    currentSeat = 1,
                ),
            )
        }
    }

    @Test
    fun snapshotExposesRequiredFieldsAndIsImmutable() {
        val engine = LudoEngine(
            board = BoardSpec(4),
            seatArms = defaultSeatArms(4, 3),
            rules = RulesConfig(yardRollAttempts = 3),
            dice = SplitMix64Dice(55L),
        )
        engine.rollWith(6)
        val snapBeforePlay = engine.snapshot()

        assertEquals(RulesConfig(yardRollAttempts = 3), snapBeforePlay.rules)
        assertEquals(1, snapBeforePlay.consecutiveSixes)
        assertEquals(3, snapBeforePlay.attemptsLeft)
        assertEquals(emptyList<Int>(), snapBeforePlay.finishedSeats)
        assertEquals(listOf(0, 0, 0), snapBeforePlay.perSeatFinishedCounts)
        assertEquals(listOf(Move(0), Move(1), Move(2), Move(3)), snapBeforePlay.legalMoves)
        assertEquals(6, snapBeforePlay.pendingRoll)

        engine.play(Move(0))
        // Earlier snapshot must remain untouched
        assertEquals(0, snapBeforePlay.tokenSteps[0])
        assertEquals(GamePhase.AwaitingMove, snapBeforePlay.phase)
        assertNotEquals(snapBeforePlay, engine.snapshot())
    }

    @Test
    fun searchCopiesThrowOnDiceAndSaveAndSyncWithCopyInto() {
        val source = LudoEngine(
            board = BoardSpec(4),
            seatArms = defaultSeatArms(4, 4),
            rules = RulesConfig(),
            dice = SplitMix64Dice(12L),
        )
        source.rollWith(6)
        source.play(Move(0))
        source.rollWith(6)

        val buf1 = source.newSearchCopy()
        val buf2 = source.newSearchCopy()

        // Search copy cannot roll() or save()
        assertThrowsISE { buf1.save() }
        buf1.play(Move(1))
        assertThrowsISE { buf1.roll() }

        // Third six on buf1 triggers forfeit because consecutiveSixes == 2 was copied
        val events = buf1.rollWith(6)
        assertEquals(
            listOf(
                GameEvent.DiceRolled(0, 6),
                GameEvent.TurnForfeited(0, ForfeitReason.THREE_SIXES),
                GameEvent.TurnPassed(1),
            ),
            events,
        )

        // copyInto overwrites buf1 back to source's exact state without mutating source
        source.copyInto(buf1)
        assertEquals(source.snapshot(), buf1.snapshot())

        // fromSnapshotForSearch preserves consecutiveSixes = 2 and finishedSeats
        val fromSnap = LudoEngine.fromSnapshotForSearch(source.snapshot())
        assertEquals(source.snapshot(), fromSnap.snapshot())
        source.copyInto(buf2)
        assertEquals(buf2.snapshot(), fromSnap.snapshot())
    }

    @Test
    fun forcePassTurnForSearchOnlyAllowedOnActiveSearchCopy() {
        val live = LudoEngine(BoardSpec(4), defaultSeatArms(4, 4), RulesConfig(), SplitMix64Dice(1L))
        assertThrowsISE { live.forcePassTurnForSearch() }

        val search = live.newSearchCopy()
        search.rollWith(6)
        assertEquals(0, search.currentSeat)
        assertEquals(1, search.consecutiveSixes)
        assertEquals(GamePhase.AwaitingMove, search.phase)

        search.forcePassTurnForSearch()
        assertEquals(1, search.currentSeat)
        assertEquals(0, search.consecutiveSixes)
        assertEquals(GamePhase.AwaitingRoll, search.phase)
        assertEquals(null, search.pendingRoll)

        // GameOver throws
        val winSave = validBaseSave().copy(
            tokenSteps = IntArray(16).apply {
                this[0] = 57; this[1] = 57; this[2] = 57; this[3] = 57
            },
            phase = GamePhase.GameOver,
            finishedSeats = intArrayOf(0),
        )
        val overSearch = LudoEngine.fromSnapshotForSearch(LudoEngine.restore(winSave).snapshot())
        assertThrowsISE { overSearch.forcePassTurnForSearch() }
        assertThrowsISE { overSearch.rollWith(1) }
        assertThrowsISE { overSearch.play(Move(0)) }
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
