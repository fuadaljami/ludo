package ludo.engine

/** Source of 6-sided die rolls in `1..6`. */
interface DiceSource {
    fun nextRoll(): Int
}

/**
 * SplitMix64 pseudorandom generator with a single serializable `Long` state.
 */
class SplitMix64(initialState: Long) {
    var state: Long = initialState
        private set

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL // 0x9e3779b97f4a7c15
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xbf58476d1ce4e5b9
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94d049bb133111eb
        return z xor (z ushr 31)
    }

    fun nextBits32(): UInt = (nextLong() ushr 32).toUInt()
}

/**
 * Unbiased 32-bit rejection-sampling cutoff for a 6-sided die:
 * `2^32 - (2^32 mod 6) = 4,294,967,292 = 0xFFFFFFFC`.
 */
internal const val DICE_REJECTION_LIMIT: UInt = 0xFFFFFFFCu

/**
 * Maps an unsigned 32-bit bit stream to `1..6` without modulo bias.
 */
internal inline fun sampleDieFromBits(nextBits32: () -> UInt): Int {
    while (true) {
        val bits = nextBits32()
        if (bits < DICE_REJECTION_LIMIT) {
            return (bits % 6u).toInt() + 1
        }
    }
}

/**
 * Seeded, serializable unbiased dice source backed by [SplitMix64] and 32-bit rejection sampling.
 */
class SplitMix64Dice(initialState: Long) : DiceSource {
    private val rng = SplitMix64(initialState)

    val state: Long
        get() = rng.state

    override fun nextRoll(): Int = sampleDieFromBits { rng.nextBits32() }
}
