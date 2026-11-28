package ludo.app.ui.game

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import ludo.app.audio.HapticFeedbackPlayer
import ludo.app.audio.SoundEffect
import ludo.app.audio.SoundPlayer
import ludo.app.data.AppSaveState
import ludo.app.data.GameSaveRepository
import ludo.app.data.InMemorySettingsRepository
import ludo.app.data.SaveLoadResult
import ludo.app.model.AnimationSpeed
import ludo.app.model.AppSettings
import ludo.app.model.BoardTheme
import ludo.app.model.BotDifficulty
import ludo.app.model.LudoColor
import ludo.app.model.MatchMode
import ludo.app.model.PlayerController
import ludo.app.model.PlayerSetupConfig
import ludo.engine.GamePhase
import ludo.engine.Move
import ludo.engine.RulesConfig
import ludo.engine.SaveState
import ludo.engine.SplitMix64Dice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeGameSaveRepository : GameSaveRepository {
    private val mutex = Mutex()
    private val current = MutableStateFlow<AppSaveState?>(null)
    var saveGate: CompletableDeferred<Unit>? = null

    override val hasValidSave: Flow<Boolean> = current.map { it != null }

    override suspend fun save(state: AppSaveState) {
        saveGate?.await()
        mutex.withLock {
            current.value = state
        }
    }

    override suspend fun load(): SaveLoadResult = mutex.withLock {
        current.value?.let { SaveLoadResult.Valid(it) } ?: SaveLoadResult.Empty
    }

    override suspend fun clear() {
        mutex.withLock {
            current.value = null
        }
    }

    fun currentStateOrNull(): AppSaveState? = current.value
}

private class FakeSoundPlayer : SoundPlayer {
    val played = mutableListOf<SoundEffect>()
    var released = false

    override fun play(effect: SoundEffect) {
        played.add(effect)
    }

    override fun release() {
        released = true
    }
}

private class FakeHapticPlayer : HapticFeedbackPlayer {
    var diceResults = 0
    var captures = 0

    override fun onDiceResult() {
        diceResults++
    }

    override fun onCapture() {
        captures++
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTest {

    private val mainDispatcher = StandardTestDispatcher()
    private val testTimings = AnimationTimings(
        diceRollMs = 40L,
        diceSettleMs = 20L,
        yardExitMs = 30L,
        stepHopMs = 40L,
        hopFrames = 4,
        captureMs = 30L,
        finishCueMs = 20L,
        bonusCueMs = 20L,
        noMoveCueMs = 20L,
        forfeitCueMs = 30L,
        victoryCueMs = 20L,
        autoPlayDelayMs = 50L,
        botRollDelayMs = 30L,
        botMoveDelayMs = 450L,
    )

    private val twoPlayers = listOf(
        PlayerSetupConfig("Alice", LudoColor.RED),
        PlayerSetupConfig("Bob", LudoColor.YELLOW),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun rollDice_locksInputDuringPlayback_andAutoPlaysSameStepsMoves() = runTest(mainDispatcher) {
        val seedForDoubleSix = (1L..500L).first { candidate ->
            val dice = SplitMix64Dice(candidate)
            dice.nextRoll() == 6 && dice.nextRoll() == 6
        }

        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            seedFactory = { seedForDoubleSix },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
        )

        vm.rollDice()
        assertTrue(vm.uiState.value.isInputLocked)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.displayedTokenSteps[0])
        assertEquals(GamePhase.AwaitingRoll, vm.uiState.value.snapshot.phase)
        assertEquals(0, vm.uiState.value.snapshot.currentSeat)

        vm.rollDice()
        advanceUntilIdle()
        val stateAfterSecondSix = vm.uiState.value
        assertEquals(GamePhase.AwaitingMove, stateAfterSecondSix.snapshot.phase)
        assertEquals(4, stateAfterSecondSix.snapshot.legalMoves.size)
        assertFalse(stateAfterSecondSix.isInputLocked)

        vm.playMove(Move(1))
        assertTrue(vm.uiState.value.isInputLocked)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.displayedTokenSteps[1])
        assertEquals(vm.uiState.value.snapshot.tokenSteps, vm.uiState.value.displayedTokenSteps)
    }

    @Test
    fun autoPlayTriggersWhenMultipleLegalTokensShareSamePositiveSteps() = runTest(mainDispatcher) {
        val seedForThree = (1L..100L).first { SplitMix64Dice(it).nextRoll() == 3 }
        val repo = FakeGameSaveRepository()
        val initialSave = AppSaveState.fromEngine(
            matchId = 1L,
            engineSave = SaveState(
                arms = 4,
                seatArms = intArrayOf(0, 2),
                rules = RulesConfig(),
                tokenSteps = intArrayOf(
                    12, 0, 12, 0,
                    0, 0, 0, 0,
                ),
                currentSeat = 0,
                phase = GamePhase.AwaitingMove,
                pendingRoll = 3,
                consecutiveSixes = 0,
                attemptsLeft = 1,
                finishedSeats = intArrayOf(),
                diceState = seedForThree,
            ),
            mode = MatchMode.PASS_AND_PLAY,
            players = twoPlayers,
            botRngStates = listOf(null, null),
            totalTurns = 5,
            totalCaptures = 0,
        )

        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo,
            initialSave = initialSave,
        )

        advanceUntilIdle()
        assertEquals(15, vm.uiState.value.displayedTokenSteps[0])
        assertEquals(12, vm.uiState.value.displayedTokenSteps[2])
        assertEquals(1, vm.uiState.value.snapshot.currentSeat)
    }

    @Test
    fun stepByStepHopAnimation_andBackgroundFastForward() = runTest(mainDispatcher) {
        val seedForSix = (1L..50L).first { candidate ->
            val dice = SplitMix64Dice(candidate)
            dice.nextRoll() == 6 && dice.nextRoll() in 2..5
        }

        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            seedFactory = { seedForSix },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
        )
        vm.setAutoPlaySingleMove(false)

        vm.rollDice()
        advanceUntilIdle()
        assertEquals(6, vm.uiState.value.diceValue)
        vm.playMove(Move(0))
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.displayedTokenSteps[0])

        vm.rollDice()
        advanceUntilIdle()
        val roll2 = vm.uiState.value.diceValue!!
        assertTrue(roll2 in 2..5)
        assertEquals(listOf(Move(0)), vm.uiState.value.snapshot.legalMoves)

        vm.playMove(Move(0))
        advanceTimeBy(testTimings.stepHopMs / 2)
        assertTrue(vm.uiState.value.isPlayingEvents)

        vm.onAppBackgrounded()
        assertFalse(vm.uiState.value.isPlayingEvents)
        assertEquals(null, vm.uiState.value.activeHop)
        assertEquals(1 + roll2, vm.uiState.value.displayedTokenSteps[0])
        assertEquals(vm.uiState.value.snapshot.tokenSteps, vm.uiState.value.displayedTokenSteps)
        assertEquals(vm.uiState.value.snapshot.currentSeat, vm.uiState.value.displayedCurrentSeat)
    }

    @Test
    fun fullTwoPlayerMatch_playsToCompletion_andClearsSaveOnGameOver() = runTest(mainDispatcher) {
        val repo = FakeGameSaveRepository()
        val sounds = FakeSoundPlayer()
        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            seedFactory = { 12345L },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo,
            soundPlayer = sounds,
        )
        vm.setReduceMotion(true)

        vm.rollDice()
        advanceUntilIdle()
        assertNotNull(repo.currentStateOrNull())

        var actions = 0
        while (!vm.uiState.value.showResults && actions < 5000) {
            val state = vm.uiState.value
            when (state.snapshot.phase) {
                GamePhase.AwaitingRoll -> vm.rollDice()
                GamePhase.AwaitingMove -> vm.playMove(state.snapshot.legalMoves.first())
                GamePhase.GameOver -> break
            }
            advanceUntilIdle()
            actions++
        }

        val finalState = vm.uiState.value
        assertEquals(GamePhase.GameOver, finalState.snapshot.phase)
        assertTrue(finalState.showResults)
        assertNull("Save repository must be cleared on GameOver", repo.currentStateOrNull())
        assertTrue(SoundEffect.VICTORY in sounds.played)

        val results = vm.buildMatchResults()
        assertEquals(2, results.standings.size)
        assertEquals(1, results.standings[0].rank)
        assertEquals(4, results.standings[0].finishedCount)
    }

    @Test
    fun botTurns_respectPacingDelay_pauseSafety_andPersistenceSync() = runTest(mainDispatcher) {
        val seedForSix = (1L..50L).first { SplitMix64Dice(it).nextRoll() == 6 }
        val repo = FakeGameSaveRepository()
        val vsBotPlayers = listOf(
            PlayerSetupConfig("You", LudoColor.RED, PlayerController.Human),
            PlayerSetupConfig("Bot 1", LudoColor.GREEN, PlayerController.Bot(BotDifficulty.MEDIUM)),
        )
        val initialSave = AppSaveState.fromEngine(
            matchId = 7L,
            engineSave = SaveState(
                arms = 4,
                seatArms = intArrayOf(0, 2),
                rules = RulesConfig(),
                tokenSteps = intArrayOf(10, 0, 0, 0, 0, 0, 0, 0),
                currentSeat = 1,
                phase = GamePhase.AwaitingRoll,
                pendingRoll = null,
                consecutiveSixes = 0,
                attemptsLeft = 1,
                finishedSeats = intArrayOf(),
                diceState = seedForSix,
            ),
            mode = MatchMode.VS_BOTS,
            players = vsBotPlayers,
            botRngStates = listOf(null, 99L),
            totalTurns = 2,
            totalCaptures = 0,
        )

        val vm = GameViewModel(
            playerConfigs = vsBotPlayers,
            mode = MatchMode.VS_BOTS,
            matchId = 7L,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo,
            initialSave = initialSave,
        )

        assertTrue(vm.uiState.value.isInputLocked)
        assertFalse(vm.uiState.value.canRoll)

        advanceTimeBy(testTimings.botRollDelayMs + testTimings.diceRollMs + testTimings.diceSettleMs + 20L)
        runCurrent()
        assertEquals(GamePhase.AwaitingMove, vm.uiState.value.snapshot.phase)
        assertEquals(1, vm.uiState.value.snapshot.currentSeat)
        assertEquals(6, vm.uiState.value.snapshot.pendingRoll)
        assertTrue(vm.uiState.value.isBotThinking)

        val savedMidTurn = repo.currentStateOrNull()
        assertNotNull(savedMidTurn)
        assertEquals(GamePhase.AwaitingMove, savedMidTurn!!.engineSave.phase)
        assertEquals(6, savedMidTurn.engineSave.pendingRoll)

        vm.setPaused(true)
        advanceTimeBy(testTimings.botMoveDelayMs + 200L)
        runCurrent()
        assertEquals(0, vm.uiState.value.snapshot.tokenSteps[4])
        assertEquals(vm.uiState.value.snapshot.tokenSteps, repo.currentStateOrNull()!!.engineSave.tokenSteps)

        vm.setPaused(false)
        advanceTimeBy(testTimings.botMoveDelayMs + 50L)
        runCurrent()
        assertEquals(1, vm.uiState.value.snapshot.tokenSteps[4])
        assertEquals(1, repo.currentStateOrNull()!!.engineSave.tokenSteps[4])
    }

    @Test
    fun botVsBotMatch_playsToCompletionCleanly() = runTest(mainDispatcher) {
        val repo = FakeGameSaveRepository()
        val twoBots = listOf(
            PlayerSetupConfig("Bot 1", LudoColor.RED, PlayerController.Bot(BotDifficulty.MEDIUM)),
            PlayerSetupConfig("Bot 2", LudoColor.BLUE, PlayerController.Bot(BotDifficulty.EASY)),
        )
        val vm = GameViewModel(
            playerConfigs = twoBots,
            mode = MatchMode.VS_BOTS,
            seedFactory = { 42L },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo,
        )
        vm.setReduceMotion(true)
        advanceUntilIdle()

        assertEquals(GamePhase.GameOver, vm.uiState.value.snapshot.phase)
        assertTrue(vm.uiState.value.showResults)
        assertNull(repo.currentStateOrNull())
    }

    @Test
    fun writeBeforeDisplay_blocksDiceDisplayUntilSaveCompletes() = runTest(mainDispatcher) {
        val seedForSix = (1L..50L).first { SplitMix64Dice(it).nextRoll() == 6 }
        val repo = FakeGameSaveRepository()
        val gate = CompletableDeferred<Unit>()
        repo.saveGate = gate

        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            seedFactory = { seedForSix },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo,
        )

        vm.rollDice()
        runCurrent()
        // Save is still suspended at gate -> UI must NOT have received diceValue or target snapshot yet
        assertNull(vm.uiState.value.diceValue)
        assertEquals(GamePhase.AwaitingRoll, vm.uiState.value.snapshot.phase)

        // Complete durable persistence -> UI now receives roll
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(6, vm.uiState.value.diceValue)
        assertNotNull(repo.currentStateOrNull())
    }

    @Test
    fun audioAndHaptics_fireOnEventsAndRespectSettings() = runTest(mainDispatcher) {
        val seedForCapture = (1L..50L).first { SplitMix64Dice(it).nextRoll() == 3 }
        val repo = FakeGameSaveRepository()
        val settingsRepo = InMemorySettingsRepository(AppSettings(soundEnabled = true, hapticsEnabled = true))
        val sounds = FakeSoundPlayer()
        val haptics = FakeHapticPlayer()

        // Seat 0 at steps=1 -> abs 0; roll 3 -> abs 3. Place seat 1 (arm 2, start 26) at steps=30 -> abs=(26+30-1)%52=3 (non-safe!)
        val initialSave = AppSaveState.fromEngine(
            matchId = 10L,
            engineSave = SaveState(
                arms = 4,
                seatArms = intArrayOf(0, 2),
                rules = RulesConfig(),
                tokenSteps = intArrayOf(1, 0, 0, 0, 30, 0, 0, 0),
                currentSeat = 0,
                phase = GamePhase.AwaitingRoll,
                pendingRoll = null,
                consecutiveSixes = 0,
                attemptsLeft = 1,
                finishedSeats = intArrayOf(),
                diceState = seedForCapture,
            ),
            mode = MatchMode.PASS_AND_PLAY,
            players = twoPlayers,
            botRngStates = listOf(null, null),
            totalTurns = 10,
            totalCaptures = 0,
        )

        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo,
            settingsRepository = settingsRepo,
            soundPlayer = sounds,
            hapticPlayer = haptics,
            initialSave = initialSave,
        )
        vm.setAutoPlaySingleMove(false)
        advanceUntilIdle()

        vm.rollDice()
        advanceUntilIdle()
        assertTrue(SoundEffect.DICE_RATTLE in sounds.played)
        assertEquals(1, haptics.diceResults)

        vm.playMove(Move(0))
        advanceUntilIdle()
        assertEquals(3, sounds.played.count { it == SoundEffect.TOKEN_HOP })
        assertTrue(SoundEffect.CAPTURE in sounds.played)
        assertTrue(SoundEffect.BONUS_ROLL in sounds.played)
        assertEquals(1, haptics.captures)

        // Disable sound & haptics via SettingsRepository and roll again -> no new audio/haptics
        val prevSounds = sounds.played.size
        settingsRepo.setSoundEnabled(false)
        settingsRepo.setHapticsEnabled(false)
        advanceUntilIdle()

        vm.rollDice()
        advanceUntilIdle()
        assertEquals(prevSounds, sounds.played.size)
        assertEquals(1, haptics.diceResults)
    }

    @Test
    fun reduceMotion_keepsBotPacingReadableAndDisablesDiceTumble() = runTest(mainDispatcher) {
        val seedForSix = (1L..50L).first { SplitMix64Dice(it).nextRoll() == 6 }
        val vsBotPlayers = listOf(
            PlayerSetupConfig("You", LudoColor.RED, PlayerController.Human),
            PlayerSetupConfig("Bot 1", LudoColor.GREEN, PlayerController.Bot(BotDifficulty.EASY)),
        )
        val initialSave = AppSaveState.fromEngine(
            matchId = 11L,
            engineSave = SaveState(
                arms = 4,
                seatArms = intArrayOf(0, 2),
                rules = RulesConfig(),
                tokenSteps = intArrayOf(5, 0, 0, 0, 0, 0, 0, 0),
                currentSeat = 1,
                phase = GamePhase.AwaitingRoll,
                pendingRoll = null,
                consecutiveSixes = 0,
                attemptsLeft = 1,
                finishedSeats = intArrayOf(),
                diceState = seedForSix,
            ),
            mode = MatchMode.VS_BOTS,
            players = vsBotPlayers,
            botRngStates = listOf(null, 55L),
            totalTurns = 1,
            totalCaptures = 0,
        )

        val vm = GameViewModel(
            playerConfigs = vsBotPlayers,
            mode = MatchMode.VS_BOTS,
            engineDispatcher = mainDispatcher,
            initialSave = initialSave,
            initialReduceMotion = true,
        )

        // Advance past reduce-motion botRollDelayMs (100ms) + diceSettleMs (35ms), bot should have rolled 6 without tumble
        advanceTimeBy(150L)
        runCurrent()
        assertEquals(GamePhase.AwaitingMove, vm.uiState.value.snapshot.phase)
        assertEquals(6, vm.uiState.value.diceValue)
        assertFalse(vm.uiState.value.isRollingDice)

        // Before 400 ms botMoveDelayMs elapses, bot must NOT have committed its move yet
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(0, vm.uiState.value.snapshot.tokenSteps[4])

        // After >= 400 ms botMoveDelayMs, bot commits move
        advanceTimeBy(150L)
        runCurrent()
        assertEquals(1, vm.uiState.value.snapshot.tokenSteps[4])
    }

    @Test
    fun settingsChanges_syncWithPauseDialogAndSettingsRepository() = runTest(mainDispatcher) {
        val settingsRepo = InMemorySettingsRepository()
        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            settingsRepository = settingsRepo,
        )

        vm.setAnimationSpeed(AnimationSpeed.FAST)
        vm.setBoardTheme(BoardTheme.CLEAN_DARK)
        vm.setAutoPlaySingleMove(false)
        advanceUntilIdle()

        val persisted = settingsRepo.settings.first()
        assertEquals(AnimationSpeed.FAST, persisted.animationSpeed)
        assertEquals(BoardTheme.CLEAN_DARK, persisted.boardTheme)
        assertFalse(persisted.autoPlaySingleMove)
        assertEquals(BoardTheme.CLEAN_DARK, vm.uiState.value.boardTheme)
    }
}
