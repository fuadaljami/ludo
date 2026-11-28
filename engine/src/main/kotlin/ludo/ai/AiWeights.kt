package ludo.ai

/**
 * AI difficulty tiers (Section 8.4).
 */
enum class AiTier {
    EASY,
    MEDIUM,
    HARD,
}

/**
 * Tunable evaluator, capture bonus, opponent-weight, and Softmax temperature parameters
 * (Sections 8.2, 8.4, 8.6, 8.7).
 *
 * Weights frozen after M4 coordinate-search tuning on disjoint tuning seeds
 * `1_000_000L..1_000_002L` (documented in `docs/AI_RESULTS.md`).
 */
data class AiWeights(
    val progress: Double = 1.0,
    val exit: Double = 30.0,
    val finished: Double = 40.0,
    val safeSquare: Double = 10.0,
    val homeColumn: Double = 10.0,
    val riskWeight: Double = 2.0,
    val riskBaseOffset: Double = 10.0,
    val captureBonusBase: Double = 45.0,
    val captureVictimStepWeight: Double = 1.5,
    val opponentWeight: Double = 2.0,
    val easyTemperature: Double = 40.0,
    val mediumTemperature: Double = 6.0,
) {
    companion object {
        val DEFAULT: AiWeights = AiWeights()
    }
}
