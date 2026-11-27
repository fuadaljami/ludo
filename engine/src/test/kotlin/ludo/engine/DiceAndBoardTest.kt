package ludo.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for SplitMix64 dice rejection sampling, BoardSpec validation,
 * RulesConfig validation, and exact integer half-up seat-to-arm assignment.
 */
class DiceAndBoardTest {

    @Test
    fun rejectionSamplingMapsLowerAndUpperAcceptedBoundariesWithoutBias() {
        // 0..5 -> 1..6
        for (i in 0u..5u) {
            val values = listOf(i).iterator()
            assertEquals(i.toInt() + 1, sampleDieFromBits { values.next() })
        }

        // Signed/unsigned midpoint 0x7FFFFFFF (2147483647 % 6 = 1 -> 2) and 0x80000000 (2147483648 % 6 = 2 -> 3)
        val midValues = listOf(0x7FFFFFFFu, 0x80000000u).iterator()
        assertEquals(2, sampleDieFromBits { midValues.next() })
        assertEquals(3, sampleDieFromBits { midValues.next() })

        // Top complete 6-bucket: 0xFFFFFFF6..0xFFFFFFFB -> 1..6
        for (offset in 0u..5u) {
            val raw = 0xFFFFFFF6u + offset
            val iter = listOf(raw).iterator()
            assertEquals(offset.toInt() + 1, sampleDieFromBits { iter.next() })
        }
    }

    @Test
    fun rejectionSamplingSkipsRejectedTailAndUnsignedMax() {
        // 0xFFFFFFFC is the first rejected value; 0xFFFFFFFF is UInt.MAX_VALUE.
        // All 4 tail values must be rejected, consuming until the accepted 0xFFFFFFFBu (-> 6).
        val scripted = listOf(
            0xFFFFFFFCu,
            0xFFFFFFFDu,
            0xFFFFFFFEu,
            0xFFFFFFFFu,
            0xFFFFFFFBu,
        ).iterator()
        assertEquals(6, sampleDieFromBits { scripted.next() })
        assertFalse("Expected entire scripted stream to be consumed", scripted.hasNext())
    }

    @Test
    fun splitMix64DiceIsDeterministicAndSeedSensitive() {
        val a1 = SplitMix64Dice(42L)
        val a2 = SplitMix64Dice(42L)
        val b = SplitMix64Dice(43L)
        val zeroSeed = SplitMix64Dice(0L)

        val seqA1 = List(100) { a1.nextRoll() }
        val seqA2 = List(100) { a2.nextRoll() }
        val seqB = List(100) { b.nextRoll() }
        val seqZero = List(100) { zeroSeed.nextRoll() }

        assertEquals(seqA1, seqA2)
        assertNotEquals(seqA1, seqB)
        assertTrue(seqA1.all { it in 1..6 })
        assertTrue(seqZero.all { it in 1..6 })
    }

    @Test
    fun defaultSeatArmsUsesExactIntegerHalfUpRounding() {
        assertEquals(listOf(0, 2), defaultSeatArms(4, 2))
        assertEquals(listOf(0, 1, 3), defaultSeatArms(4, 3))
        assertEquals(listOf(0, 1, 2, 3), defaultSeatArms(4, 4))

        // Critical ties-to-even trap check: 5 arms, 2 seats -> (2*1*5 + 2) / 4 = 3 (not 2)
        assertEquals(listOf(0, 3), defaultSeatArms(5, 2))
        assertEquals(listOf(0, 2, 3), defaultSeatArms(5, 3))
        assertEquals(listOf(0, 1, 3, 4), defaultSeatArms(5, 4))
        assertEquals(listOf(0, 1, 2, 3, 4), defaultSeatArms(5, 5))
    }

    @Test(expected = IllegalArgumentException::class)
    fun boardSpecRejectsUnsupportedArmCount3() {
        BoardSpec(3)
    }

    @Test(expected = IllegalArgumentException::class)
    fun boardSpecRejectsUnsupportedArmCount6() {
        BoardSpec(6)
    }

    @Test
    fun engineConstructorValidatesSeatArms() {
        val board = BoardSpec(4)
        val rules = RulesConfig()
        val dice = SplitMix64Dice(1L)

        assertThrowsIAE { LudoEngine(board, listOf(0), rules, dice) }
        assertThrowsIAE { LudoEngine(board, listOf(0, 1, 2, 3, 4), rules, dice) }
        assertThrowsIAE { LudoEngine(board, listOf(0, 4), rules, dice) }
        assertThrowsIAE { LudoEngine(board, listOf(-1, 2), rules, dice) }
        assertThrowsIAE { LudoEngine(board, listOf(1, 1), rules, dice) }
    }

    @Test
    fun rulesConfigValidatesExitRollsAndYardAttempts() {
        assertThrowsIAE { RulesConfig(exitRolls = emptySet()) }
        assertThrowsIAE { RulesConfig(exitRolls = setOf(0, 6)) }
        assertThrowsIAE { RulesConfig(exitRolls = setOf(7)) }
        assertThrowsIAE { RulesConfig(yardRollAttempts = 0) }
    }

    @Test
    fun boardSpecIsSafeCoversAllStartsAndStarsOnBothBoards() {
        for (arms in listOf(4, 5)) {
            val board = BoardSpec(arms)
            val expectedSafe = (0 until arms).flatMap { arm -> listOf(board.start(arm), board.star(arm)) }.toSet()
            for (sq in 0 until board.loop) {
                assertEquals("Square $sq safety mismatch on $arms-arm board", sq in expectedSafe, board.isSafe(sq))
            }
        }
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
