package ludo.ai

import ludo.engine.SplitMix64

/**
 * Separate SplitMix64 PRNG for bot decisions with a single saveable [Long] state (Section 7.8 & 8.1).
 */
class BotRng(initialState: Long) {
    private val rng = SplitMix64(initialState)

    val state: Long
        get() = rng.state

    fun nextLong(): Long = rng.nextLong()

    fun nextBits32(): UInt = rng.nextBits32()

    /**
     * Returns an unbiased pseudorandom integer in `0 until bound` via 32-bit rejection sampling.
     */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive, got $bound" }
        val boundU = bound.toULong()
        val limit = 0x1_0000_0000UL - (0x1_0000_0000UL % boundU)
        while (true) {
            val bits = rng.nextBits32().toULong()
            if (bits < limit) {
                return (bits % boundU).toInt()
            }
        }
    }

    /**
     * Returns a uniform pseudorandom [Double] in `[0.0, 1.0)`.
     */
    fun nextDouble(): Double = (rng.nextLong() ushr 11) * (1.0 / (1L shl 53))
}
