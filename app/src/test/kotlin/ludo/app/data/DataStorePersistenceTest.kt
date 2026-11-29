package ludo.app.data

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import ludo.app.model.AnimationSpeed
import ludo.app.model.AppSettings
import ludo.app.model.AvatarStyle
import ludo.app.model.BoardTheme
import okio.FileSystem
import okio.Path.Companion.toPath
import ludo.app.model.BotDifficulty
import ludo.app.model.LudoColor
import ludo.app.model.MatchMode
import ludo.app.model.PlayerController
import ludo.app.model.PlayerSetupConfig
import ludo.engine.BoardSpec
import ludo.engine.GamePhase
import ludo.engine.LudoEngine
import ludo.engine.Move
import ludo.engine.RulesConfig
import ludo.engine.SaveState
import ludo.engine.SplitMix64Dice
import ludo.engine.defaultSeatArms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStorePersistenceTest {

    @get:Rule
    val tempDir = TemporaryFolder()

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    private fun samplePlayers(): List<PlayerSetupConfig> = listOf(
        PlayerSetupConfig("You", LudoColor.RED, PlayerController.Human),
        PlayerSetupConfig("Bot 1", LudoColor.GREEN, PlayerController.Bot(BotDifficulty.HARD)),
    )

    @Test
    fun saveAndResume_roundTripsStateAndMatchesUninterruptedDiceSequence() = runTest {
        val file = File(tempDir.root, DataStoreGameSaveRepository.SAVE_FILE_NAME)
        val scope1 = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val repo1 = DataStoreGameSaveRepository.create(produceFile = { file }, scope = scope1)

        val players = samplePlayers()
        val uninterrupted = LudoEngine(
            board = BoardSpec(4),
            seatArms = defaultSeatArms(4, 2),
            rules = RulesConfig(),
            dice = SplitMix64Dice(777L),
        )
        // Advance to a mid-turn pending roll on seat 0 or 1
        uninterrupted.roll()
        if (uninterrupted.phase == GamePhase.AwaitingMove) {
            uninterrupted.play(uninterrupted.legalMoves().first())
        }
        uninterrupted.roll()

        val saved = AppSaveState.fromEngine(
            matchId = 42L,
            engineSave = uninterrupted.save(),
            mode = MatchMode.VS_BOTS,
            players = players,
            botRngStates = listOf(null, 987654321L),
            totalTurns = 3,
            totalCaptures = 1,
        )
        repo1.save(saved)
        assertTrue(repo1.hasValidSave.first())
        scope1.cancel()
        advanceUntilIdle()

        // Re-open with a fresh DataStore instance pointing at the same file
        val scope2 = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val repo2 = DataStoreGameSaveRepository.create(produceFile = { file }, scope = scope2)
        val loaded = repo2.load()
        assertTrue(loaded is SaveLoadResult.Valid)
        val restoredSave = (loaded as SaveLoadResult.Valid).state
        assertEquals(saved, restoredSave)

        val resumedEngine = LudoEngine.restore(restoredSave.toEngineSaveState())
        // If in AwaitingMove, play the same move first, then verify next 10 dice rolls match uninterrupted!
        if (resumedEngine.phase == GamePhase.AwaitingMove) {
            val move = resumedEngine.legalMoves().first()
            assertEquals(uninterrupted.play(move), resumedEngine.play(move))
        }
        repeat(10) {
            if (uninterrupted.phase == GamePhase.GameOver) return@repeat
            if (uninterrupted.phase == GamePhase.AwaitingRoll) {
                assertEquals(uninterrupted.roll(), resumedEngine.roll())
            }
            if (uninterrupted.phase == GamePhase.AwaitingMove) {
                val move = uninterrupted.legalMoves().first()
                assertEquals(uninterrupted.play(move), resumedEngine.play(move))
            }
        }
        assertEquals(uninterrupted.snapshot(), resumedEngine.snapshot())

        // Clear on GameOver removes save
        repo2.clear()
        assertFalse(repo2.hasValidSave.first())
        assertEquals(SaveLoadResult.Empty, repo2.load())
        scope2.cancel()
        advanceUntilIdle()
    }

    @Test
    fun schemaMismatch_corruptJson_seatParity_andInvariantFailures_discardSaveCleanly() = runTest {
        val players = samplePlayers()
        val validEngine = LudoEngine(
            board = BoardSpec(4),
            seatArms = defaultSeatArms(4, 2),
            rules = RulesConfig(),
            dice = SplitMix64Dice(123L),
        )
        validEngine.roll()
        val baseSave = AppSaveState.fromEngine(
            matchId = 1L,
            engineSave = validEngine.save(),
            mode = MatchMode.VS_BOTS,
            players = players,
            botRngStates = listOf(null, 55L),
            totalTurns = 1,
            totalCaptures = 0,
        )

        // 1. Corrupt raw JSON
        run {
            val file = File(tempDir.root, "corrupt_save.json")
            file.writeText("{not valid json!!!")
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
            val repo = DataStoreGameSaveRepository.create(produceFile = { file }, scope = scope)
            val result = repo.load()
            assertTrue("Expected InvalidDiscarded, got $result", result is SaveLoadResult.InvalidDiscarded)
            assertFalse(repo.hasValidSave.first())
            assertEquals(SaveLoadResult.Empty, repo.load())
            scope.cancel()
        }

        // 2. Schema version mismatch
        run {
            val file = File(tempDir.root, "schema_mismatch.json")
            file.writeText(json.encodeToString(baseSave.copy(schemaVersion = 99)))
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
            val repo = DataStoreGameSaveRepository.create(produceFile = { file }, scope = scope)
            val result = repo.load()
            assertTrue(result is SaveLoadResult.InvalidDiscarded)
            assertEquals(SaveLoadResult.Empty, repo.load())
            scope.cancel()
        }

        // 3. Seat count parity mismatch
        run {
            val file = File(tempDir.root, "seat_parity.json")
            val badPlayers = listOf(PlayerSetupConfig("Only One", LudoColor.RED))
            file.writeText(json.encodeToString(baseSave.copy(players = badPlayers)))
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
            val repo = DataStoreGameSaveRepository.create(produceFile = { file }, scope = scope)
            val result = repo.load()
            assertTrue(result is SaveLoadResult.InvalidDiscarded)
            assertEquals(SaveLoadResult.Empty, repo.load())
            scope.cancel()
        }

        // 4. Engine invariant failure (e.g., out-of-range tokenSteps = 999)
        run {
            val file = File(tempDir.root, "invariant_bad.json")
            val badSteps = baseSave.engineSave.tokenSteps.toMutableList().apply { set(0, 999) }
            val badSave = baseSave.copy(engineSave = baseSave.engineSave.copy(tokenSteps = badSteps))
            file.writeText(json.encodeToString(badSave))
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
            val repo = DataStoreGameSaveRepository.create(produceFile = { file }, scope = scope)
            val result = repo.load()
            assertTrue(result is SaveLoadResult.InvalidDiscarded)
            assertEquals(SaveLoadResult.Empty, repo.load())
            scope.cancel()
        }
    }

    @Test
    fun settingsDataStore_persistsAllFields_andRecoversSilentlyFromCorruption() = runTest {
        val file = File(tempDir.root, DataStoreSettingsRepository.SETTINGS_FILE_NAME)
        val scope1 = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val repo1 = DataStoreSettingsRepository.create(produceFile = { file }, scope = scope1)

        assertEquals(AppSettings(), repo1.settings.first())
        repo1.setSoundEnabled(false)
        repo1.setHapticsEnabled(false)
        repo1.setAnimationSpeed(AnimationSpeed.FAST)
        repo1.setAutoPlaySingleMove(false)
        repo1.setBoardTheme(BoardTheme.CLASSIC_VIBRANT)
        repo1.setAvatarStyle(AvatarStyle.PORTRAITS)

        val updated = repo1.settings.first()
        assertEquals(
            AppSettings(
                soundEnabled = false,
                hapticsEnabled = false,
                animationSpeed = AnimationSpeed.FAST,
                autoPlaySingleMove = false,
                boardTheme = BoardTheme.CLASSIC_VIBRANT,
                avatarStyle = AvatarStyle.PORTRAITS,
            ),
            updated,
        )
        scope1.cancel()
        advanceUntilIdle()

        // Reload with a fresh DataStore instance -> AvatarStyle.PORTRAITS remains persisted
        val scopeReload = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val repoReload = DataStoreSettingsRepository.create(produceFile = { file }, scope = scopeReload)
        assertEquals(AvatarStyle.PORTRAITS, repoReload.settings.first().avatarStyle)
        scopeReload.cancel()
        advanceUntilIdle()

        // Overwrite preferences proto file with corrupt garbage bytes -> ReplaceFileCorruptionHandler falls back to defaults silently
        file.writeBytes(byteArrayOf(0x00, 0x7F, -1, 0x13, 0x37, 0x42))
        val scope2 = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val repo2 = DataStoreSettingsRepository.create(produceFile = { file }, scope = scope2)
        assertEquals(AppSettings(), repo2.settings.first())
        scope2.cancel()
        advanceUntilIdle()
    }

    @Test
    fun settingsDataStore_unknownAvatarStyle_fallsBackSafelyToMascots() = runTest {
        val file = File(tempDir.root, "unknown_avatar_settings.preferences_pb")
        val rawScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val rawStore = PreferenceDataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = PreferencesSerializer,
                producePath = { file.absolutePath.toPath() },
            ),
            scope = rawScope,
        )
        rawStore.edit { it[stringPreferencesKey("avatar_style")] = "UNKNOWN_LEGACY_STYLE" }
        rawScope.cancel()
        advanceUntilIdle()

        val repoScope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        val repo = DataStoreSettingsRepository.create(produceFile = { file }, scope = repoScope)
        assertEquals(AvatarStyle.MASCOTS, repo.settings.first().avatarStyle)
        repoScope.cancel()
        advanceUntilIdle()
    }
}
