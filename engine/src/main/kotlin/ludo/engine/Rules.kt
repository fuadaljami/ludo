package ludo.engine

/** Policy for rolling three consecutive 6s in a single turn. */
enum class ThreeSixesPolicy {
    FORFEIT_TURN,
    NONE,
}

/** Blockade policy (v1 only supports [OFF]). */
enum class BlockadePolicy {
    OFF,
}

/** Condition that ends the match. */
enum class EndCondition {
    /** Match ends as soon as one seat finishes all 4 tokens. */
    FIRST_FINISHER,

    /** Play continues until all but one seat have finished; the last seat takes the final rank. */
    FULL_RANKING,
}

/**
 * Immutable rules configuration. Defaults match the v1 specification (Section 4.1).
 */
data class RulesConfig(
    val exitRolls: Set<Int> = setOf(6),
    val exactFinish: Boolean = true,
    val bonusOnSix: Boolean = true,
    val bonusOnCapture: Boolean = true,
    val bonusOnFinish: Boolean = true,
    val bonusRequiresMove: Boolean = true,
    val threeSixes: ThreeSixesPolicy = ThreeSixesPolicy.FORFEIT_TURN,
    val yardRollAttempts: Int = 1,
    val blockade: BlockadePolicy = BlockadePolicy.OFF,
    val endCondition: EndCondition = EndCondition.FIRST_FINISHER,
) {
    init {
        require(exitRolls.isNotEmpty() && exitRolls.all { it in 1..6 }) {
            "exitRolls must be a non-empty subset of 1..6, got $exitRolls"
        }
        require(yardRollAttempts >= 1) {
            "yardRollAttempts must be >= 1, got $yardRollAttempts"
        }
    }
}
