package ludo.app.data

import kotlinx.serialization.Serializable
import ludo.app.model.MatchMode
import ludo.app.model.PlayerController
import ludo.app.model.PlayerSetupConfig
import ludo.engine.BlockadePolicy
import ludo.engine.EndCondition
import ludo.engine.GamePhase
import ludo.engine.LudoEngine
import ludo.engine.RulesConfig
import ludo.engine.SaveState
import ludo.engine.ThreeSixesPolicy

@Serializable
data class SerializableRulesConfig(
    val exitRolls: List<Int> = listOf(6),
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
    fun toRulesConfig(): RulesConfig = RulesConfig(
        exitRolls = exitRolls.toSet(),
        exactFinish = exactFinish,
        bonusOnSix = bonusOnSix,
        bonusOnCapture = bonusOnCapture,
        bonusOnFinish = bonusOnFinish,
        bonusRequiresMove = bonusRequiresMove,
        threeSixes = threeSixes,
        yardRollAttempts = yardRollAttempts,
        blockade = blockade,
        endCondition = endCondition,
    )

    companion object {
        fun fromRulesConfig(rules: RulesConfig): SerializableRulesConfig = SerializableRulesConfig(
            exitRolls = rules.exitRolls.sorted(),
            exactFinish = rules.exactFinish,
            bonusOnSix = rules.bonusOnSix,
            bonusOnCapture = rules.bonusOnCapture,
            bonusOnFinish = rules.bonusOnFinish,
            bonusRequiresMove = rules.bonusRequiresMove,
            threeSixes = rules.threeSixes,
            yardRollAttempts = rules.yardRollAttempts,
            blockade = rules.blockade,
            endCondition = rules.endCondition,
        )
    }
}

@Serializable
data class SerializableSaveState(
    val arms: Int,
    val seatArms: List<Int>,
    val rules: SerializableRulesConfig,
    val tokenSteps: List<Int>,
    val currentSeat: Int,
    val phase: GamePhase,
    val pendingRoll: Int? = null,
    val consecutiveSixes: Int,
    val attemptsLeft: Int,
    val finishedSeats: List<Int> = emptyList(),
    val diceState: Long,
) {
    fun toEngineSaveState(): SaveState = SaveState(
        arms = arms,
        seatArms = seatArms.toIntArray(),
        rules = rules.toRulesConfig(),
        tokenSteps = tokenSteps.toIntArray(),
        currentSeat = currentSeat,
        phase = phase,
        pendingRoll = pendingRoll,
        consecutiveSixes = consecutiveSixes,
        attemptsLeft = attemptsLeft,
        finishedSeats = finishedSeats.toIntArray(),
        diceState = diceState,
    )

    companion object {
        fun fromEngineSaveState(save: SaveState): SerializableSaveState = SerializableSaveState(
            arms = save.arms,
            seatArms = save.seatArms.toList(),
            rules = SerializableRulesConfig.fromRulesConfig(save.rules),
            tokenSteps = save.tokenSteps.toList(),
            currentSeat = save.currentSeat,
            phase = save.phase,
            pendingRoll = save.pendingRoll,
            consecutiveSixes = save.consecutiveSixes,
            attemptsLeft = save.attemptsLeft,
            finishedSeats = save.finishedSeats.toList(),
            diceState = save.diceState,
        )
    }
}

/**
 * Persisted match wrapper for `:app` (Spec Section 10.5).
 */
@Serializable
data class AppSaveState(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val matchId: Long = 0L,
    val engineSave: SerializableSaveState,
    val mode: MatchMode,
    val players: List<PlayerSetupConfig>,
    val botRngStates: List<Long?>,
    val totalTurns: Int = 1,
    val totalCaptures: Int = 0,
) {
    fun toEngineSaveState(): SaveState = engineSave.toEngineSaveState()

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        fun fromEngine(
            matchId: Long,
            engineSave: SaveState,
            mode: MatchMode,
            players: List<PlayerSetupConfig>,
            botRngStates: List<Long?>,
            totalTurns: Int,
            totalCaptures: Int,
        ): AppSaveState = AppSaveState(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            matchId = matchId,
            engineSave = SerializableSaveState.fromEngineSaveState(engineSave),
            mode = mode,
            players = players,
            botRngStates = botRngStates,
            totalTurns = totalTurns,
            totalCaptures = totalCaptures,
        )
    }
}

/**
 * Validates [AppSaveState] schema version, UI/engine seat-count parity, bot RNG parity,
 * and full [LudoEngine] structural/game invariants. Returns `null` if valid, or a user-safe
 * failure reason if invalid.
 */
fun validateAppSaveState(state: AppSaveState): String? {
    if (state.schemaVersion != AppSaveState.CURRENT_SCHEMA_VERSION) {
        return "Saved match used unsupported schema v${state.schemaVersion} and was discarded."
    }
    if (state.engineSave.arms != 4) {
        return "Saved match board configuration (${state.engineSave.arms} arms) is not supported and was discarded."
    }
    if (state.players.size != state.engineSave.seatArms.size) {
        return "Saved match seat count did not match engine state and was discarded."
    }
    if (state.botRngStates.size != state.players.size) {
        return "Saved match bot state was incomplete and was discarded."
    }
    if (state.players.map { it.color }.toSet().size != state.players.size) {
        return "Saved match player colors were invalid and were discarded."
    }
    for (seat in state.players.indices) {
        val controller = state.players[seat].controller
        if (controller is PlayerController.Bot && state.botRngStates[seat] == null) {
            return "Saved match bot RNG state was missing and was discarded."
        }
    }
    if (state.totalTurns < 1 || state.totalCaptures < 0) {
        return "Saved match counters were invalid and were discarded."
    }
    if (state.engineSave.phase == GamePhase.GameOver) {
        return "Saved match was already completed and was cleared."
    }
    return try {
        LudoEngine.restore(state.toEngineSaveState())
        null
    } catch (_: IllegalArgumentException) {
        "Saved match failed state validation and was discarded."
    }
}
