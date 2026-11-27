package ludo.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Section 7 statistical dice tests:
 * - Chi-square goodness-of-fit on 1,000,000 rolls across >= 5 fixed seeds (<= 20.5, 5 df, p < 0.001)
 * - Chi-square independence on 500,000 non-overlapping consecutive pairs (<= 52.6, 25 df, p < 0.001)
 * - Determinism across same/different seeds
 * - Mid-game save/restore future-roll equivalence
 */
class DiceStatisticalTest {

    private val fixedSeeds = listOf(
        1L,
        42L,
        123456789L,
        -987654321L,
        0x5EEDBEEFL,
        0L,
    )

    @Test
    fun chiSquareGoodnessOfFitAcrossSixFixedSeeds() {
        val sampleSize = 1_000_000
        val expected = sampleSize / 6.0
        val maxChiSquare = 20.5 // 5 degrees of freedom, p < 0.001

        for (seed in fixedSeeds) {
            val dice = SplitMix64Dice(seed)
            val counts = IntArray(6)
            for (i in 0 until sampleSize) {
                val roll = dice.nextRoll()
                counts[roll - 1]++
            }
            var chiSquare = 0.0
            for (face in 0 until 6) {
                val diff = counts[face] - expected
                chiSquare += (diff * diff) / expected
            }
            assertTrue(
                "Seed $seed failed goodness-of-fit chi-square: $chiSquare > $maxChiSquare (counts=${counts.toList()})",
                chiSquare <= maxChiSquare,
            )
        }
    }

    @Test
    fun chiSquareIndependenceOnNonOverlappingConsecutivePairs() {
        val pairCount = 500_000 // 1,000,000 rolls -> 500,000 non-overlapping pairs
        val maxChiSquare = 52.6 // 25 degrees of freedom, p < 0.001

        for (seed in fixedSeeds) {
            val dice = SplitMix64Dice(seed)
            val table = Array(6) { IntArray(6) }
            val rowTotals = IntArray(6)
            val colTotals = IntArray(6)

            for (i in 0 until pairCount) {
                val r0 = dice.nextRoll() - 1
                val r1 = dice.nextRoll() - 1
                table[r0][r1]++
                rowTotals[r0]++
                colTotals[r1]++
            }

            var chiSquare = 0.0
            for (r0 in 0 until 6) {
                for (r1 in 0 until 6) {
                    val expected = (rowTotals[r0].toDouble() * colTotals[r1].toDouble()) / pairCount.toDouble()
                    val diff = table[r0][r1] - expected
                    chiSquare += (diff * diff) / expected
                }
            }

            assertTrue(
                "Seed $seed failed non-overlapping pair independence chi-square: $chiSquare > $maxChiSquare",
                chiSquare <= maxChiSquare,
            )
        }
    }

    @Test
    fun determinismAndSeedSensitivity() {
        val a1 = SplitMix64Dice(20261127L)
        val a2 = SplitMix64Dice(20261127L)
        val b = SplitMix64Dice(20261128L)

        val seqA1 = IntArray(10_000) { a1.nextRoll() }
        val seqA2 = IntArray(10_000) { a2.nextRoll() }
        val seqB = IntArray(10_000) { b.nextRoll() }

        assertTrue(seqA1.contentEquals(seqA2))
        assertNotEquals(seqA1.toList(), seqB.toList())
    }

    @Test
    fun midGameSaveAndRestoreProducesIdenticalFutureRolls() {
        // Test saving and restoring both in AwaitingRoll and in AwaitingMove
        for (targetPhase in listOf(GamePhase.AwaitingRoll, GamePhase.AwaitingMove)) {
            val original = LudoEngine(
                board = BoardSpec(4),
                seatArms = defaultSeatArms(4, 4),
                rules = RulesConfig(),
                dice = SplitMix64Dice(777L),
            )

            // Advance 40 actions to reach a non-trivial mid-game state
            var stepsTaken = 0
            while (original.phase != GamePhase.GameOver && (stepsTaken < 40 || original.phase != targetPhase)) {
                when (original.phase) {
                    GamePhase.AwaitingRoll -> original.roll()
                    GamePhase.AwaitingMove -> original.play(original.legalMoves()[0])
                    GamePhase.GameOver -> break
                }
                stepsTaken++
            }
            assertEquals("Expected to reach phase $targetPhase mid-game", targetPhase, original.phase)

            val saved = original.save()
            val restored = LudoEngine.restore(saved)

            // Play both engines to completion (or 200 more rolls) and verify identical rolls & events
            val origDiceRolls = mutableListOf<Int>()
            val restDiceRolls = mutableListOf<Int>()
            var actions = 0
            while (original.phase != GamePhase.GameOver && actions < 300) {
                assertEquals(original.phase, restored.phase)
                assertEquals(original.currentSeat, restored.currentSeat)
                assertEquals(original.pendingRoll, restored.pendingRoll)

                val e1 = when (original.phase) {
                    GamePhase.AwaitingRoll -> original.roll()
                    GamePhase.AwaitingMove -> original.play(original.legalMoves()[0])
                    GamePhase.GameOver -> emptyList()
                }
                val e2 = when (restored.phase) {
                    GamePhase.AwaitingRoll -> restored.roll()
                    GamePhase.AwaitingMove -> restored.play(restored.legalMoves()[0])
                    GamePhase.GameOver -> emptyList()
                }
                assertEquals(e1, e2)
                e1.filterIsInstance<GameEvent.DiceRolled>().forEach { origDiceRolls += it.value }
                e2.filterIsInstance<GameEvent.DiceRolled>().forEach { restDiceRolls += it.value }
                actions++
            }
            assertTrue("Expected at least 30 future rolls compared after restore", origDiceRolls.size >= 30)
            assertEquals(origDiceRolls, restDiceRolls)
        }
    }
}
