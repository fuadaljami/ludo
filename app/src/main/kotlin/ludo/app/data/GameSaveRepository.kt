package ludo.app.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.core.okio.OkioSerializer
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.dataStoreFile
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.Path.Companion.toPath

sealed interface SaveLoadResult {
    data object Empty : SaveLoadResult
    data class Valid(val state: AppSaveState) : SaveLoadResult
    data class InvalidDiscarded(val reason: String) : SaveLoadResult
}

/**
 * Abstraction for durable match persistence across roll/move transitions.
 */
interface GameSaveRepository {
    val hasValidSave: Flow<Boolean>
    suspend fun save(state: AppSaveState)
    suspend fun load(): SaveLoadResult
    suspend fun clear()
}

internal sealed interface StoredSaveEntry {
    data object Empty : StoredSaveEntry
    data class Present(val state: AppSaveState) : StoredSaveEntry
}

internal object StoredSaveEntryOkioSerializer : OkioSerializer<StoredSaveEntry> {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    override val defaultValue: StoredSaveEntry = StoredSaveEntry.Empty

    override suspend fun readFrom(source: BufferedSource): StoredSaveEntry {
        val text = source.readUtf8().trim()
        if (text.isEmpty() || text == "null") {
            return StoredSaveEntry.Empty
        }
        return try {
            val decoded = json.decodeFromString(AppSaveState.serializer(), text)
            StoredSaveEntry.Present(decoded)
        } catch (e: SerializationException) {
            throw CorruptionException("Failed to deserialize AppSaveState", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Invalid AppSaveState data", e)
        }
    }

    override suspend fun writeTo(t: StoredSaveEntry, sink: BufferedSink) {
        val payload = when (t) {
            StoredSaveEntry.Empty -> "null"
            is StoredSaveEntry.Present -> json.encodeToString(AppSaveState.serializer(), t.state)
        }
        sink.writeUtf8(payload)
    }
}

/**
 * Jetpack DataStore-backed [GameSaveRepository] persisting [AppSaveState] as JSON (`schemaVersion = 1`).
 */
class DataStoreGameSaveRepository internal constructor(
    private val dataStore: DataStore<StoredSaveEntry>,
    private val pendingCorruptionNotice: AtomicReference<String?> = AtomicReference(null),
) : GameSaveRepository {

    override val hasValidSave: Flow<Boolean> = dataStore.data.map { entry ->
        entry is StoredSaveEntry.Present && validateAppSaveState(entry.state) == null
    }

    override suspend fun save(state: AppSaveState) {
        pendingCorruptionNotice.set(null)
        val copy = state.copy(
            players = state.players.toList(),
            botRngStates = state.botRngStates.toList(),
            engineSave = state.engineSave.copy(
                seatArms = state.engineSave.seatArms.toList(),
                tokenSteps = state.engineSave.tokenSteps.toList(),
                finishedSeats = state.engineSave.finishedSeats.toList(),
            ),
        )
        dataStore.updateData { StoredSaveEntry.Present(copy) }
    }

    override suspend fun load(): SaveLoadResult {
        val entry = dataStore.data.first()
        val corruptionNotice = pendingCorruptionNotice.getAndSet(null)
        if (corruptionNotice != null) {
            return SaveLoadResult.InvalidDiscarded(corruptionNotice)
        }
        return when (entry) {
            StoredSaveEntry.Empty -> SaveLoadResult.Empty
            is StoredSaveEntry.Present -> {
                val failure = validateAppSaveState(entry.state)
                if (failure != null) {
                    dataStore.updateData { StoredSaveEntry.Empty }
                    SaveLoadResult.InvalidDiscarded(failure)
                } else {
                    SaveLoadResult.Valid(entry.state)
                }
            }
        }
    }

    override suspend fun clear() {
        pendingCorruptionNotice.set(null)
        dataStore.updateData { StoredSaveEntry.Empty }
    }

    companion object {
        const val SAVE_FILE_NAME = "ludo_match_save.json"

        fun create(
            produceFile: () -> File,
            scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        ): DataStoreGameSaveRepository {
            val corruptionNotice = AtomicReference<String?>(null)
            val dataStore = DataStoreFactory.create(
                storage = OkioStorage(
                    fileSystem = FileSystem.SYSTEM,
                    serializer = StoredSaveEntryOkioSerializer,
                    producePath = { produceFile().absolutePath.toPath() },
                ),
                corruptionHandler = ReplaceFileCorruptionHandler {
                    corruptionNotice.set(
                        "Saved match was corrupted or incompatible and was discarded.",
                    )
                    StoredSaveEntry.Empty
                },
                scope = scope,
            )
            return DataStoreGameSaveRepository(dataStore, corruptionNotice)
        }

        fun create(context: Context): DataStoreGameSaveRepository =
            create(produceFile = { context.applicationContext.dataStoreFile(SAVE_FILE_NAME) })
    }
}
