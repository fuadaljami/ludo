package ludo.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ludo.app.model.MatchMode
import ludo.app.model.PlayerSetupConfig
import ludo.engine.SaveState

/**
 * Persisted snapshot wrapper for `:app` (Spec Section 10.5).
 * Stored in-memory during M4 and swapped for Jetpack DataStore in M5.
 */
data class GameSaveRecord(
    val schemaVersion: Int = 1,
    val engineSave: SaveState,
    val mode: MatchMode,
    val players: List<PlayerSetupConfig>,
    val botRngStates: List<Long?>,
    val totalTurns: Int,
    val totalCaptures: Int,
)

/**
 * Abstraction for durable match persistence across roll/move transitions.
 */
interface GameSaveRepository {
    suspend fun save(record: GameSaveRecord)
    suspend fun load(): GameSaveRecord?
    suspend fun clear()
}

/**
 * M4 in-memory [GameSaveRepository] implementation with defensive array copies guarded by a [Mutex].
 */
class InMemoryGameSaveRepository : GameSaveRepository {
    private val mutex = Mutex()
    private var current: GameSaveRecord? = null

    override suspend fun save(record: GameSaveRecord) {
        mutex.withLock {
            current = defensiveCopy(record)
        }
    }

    override suspend fun load(): GameSaveRecord? = mutex.withLock {
        current?.let(::defensiveCopy)
    }

    override suspend fun clear() {
        mutex.withLock {
            current = null
        }
    }

    private fun defensiveCopy(record: GameSaveRecord): GameSaveRecord =
        record.copy(
            engineSave = record.engineSave.copy(
                seatArms = record.engineSave.seatArms.copyOf(),
                tokenSteps = record.engineSave.tokenSteps.copyOf(),
                finishedSeats = record.engineSave.finishedSeats.copyOf(),
            ),
            players = record.players.toList(),
            botRngStates = record.botRngStates.toList(),
        )
}
