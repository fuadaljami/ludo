package ludo.ai

import ludo.engine.GameSnapshot
import ludo.engine.Move

/**
 * Bot policy interface (Section 8.1). Bots see only immutable [GameSnapshot]s and never
 * receive the engine's [ludo.engine.DiceSource].
 */
interface Bot {
    fun chooseMove(view: GameSnapshot, roll: Int, legal: List<Move>): Move
}
