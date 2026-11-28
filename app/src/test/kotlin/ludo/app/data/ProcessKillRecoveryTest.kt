package ludo.app.data

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import ludo.ai.BotRng
import ludo.ai.SoftmaxBot
import ludo.app.model.BotDifficulty
import ludo.app.model.LudoColor
import ludo.app.model.MatchMode
import ludo.app.model.PlayerController
import ludo.app.model.PlayerSetupConfig
import ludo.app.ui.game.AnimationTimings
import ludo.app.ui.game.GameViewModel
import ludo.engine.GamePhase
import ludo.engine.LudoEngine
import ludo.engine.Move
import ludo.engine.RulesConfig
import ludo.engine.SaveState
import ludo.engine.SplitMix64Dice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ProcessKillRecoveryTest {

    @get:Rule
    val tempDir = TemporaryFolder()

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

    private val humanPlayers = listOf(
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
    fun killPointA_afterDiceRollBeforeMove_resumesPendingRollWithoutRerolling() = runTest(mainDispatcher) {
        val seedForDoubleSix = (1L..500L).first { candidate ->
            val dice = SplitMix64Dice(candidate)
            dice.nextRoll() == 6 && dice.nextRoll() == 6
        }
        val saveFile = File(tempDir.root, "kill_after_roll.json")

        val scope1 = CoroutineScope(mainDispatcher + Job())
        val repo1 = DataStoreGameSaveRepository.create(produceFile = { saveFile }, scope = scope1)
        val vm1 = GameViewModel(
            playerConfigs = humanPlayers,
            matchId = 101L,
            seedFactory = { seedForDoubleSix },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo1,
        )
        vm1.setAutoPlaySingleMove(false)
        vm1.rollDice()
        advanceUntilIdle()
        assertEquals(6, vm1.uiState.value.snapshot.pendingRoll)
        assertEquals(GamePhase.AwaitingMove, vm1.uiState.value.snapshot.phase)

        // Simulate process kill: discard VM1 & repo1, reopen DataStore from disk
        vm1.onAppBackgrounded()
        scope1.cancel()
        advanceUntilIdle()
        val scope2 = CoroutineScope(mainDispatcher + Job())
        val repo2 = DataStoreGameSaveRepository.create(produceFile = { saveFile }, scope = scope2)
        val loaded = repo2.load() as SaveLoadResult.Valid
        assertEquals(6, loaded.state.engineSave.pendingRoll)
        assertEquals(GamePhase.AwaitingMove, loaded.state.engineSave.phase)

        val vm2 = GameViewModel(
            playerConfigs = loaded.state.players,
            mode = loaded.state.mode,
            matchId = loaded.state.matchId,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo2,
            initialSave = loaded.state,
        )
        vm2.setAutoPlaySingleMove(false)
        advanceUntilIdle()
        assertEquals(6, vm2.uiState.value.diceValue)
        assertEquals(GamePhase.AwaitingMove, vm2.uiState.value.snapshot.phase)
        assertTrue(vm2.uiState.value.canSelectToken)

        // Playing Move(0) and rolling bonus roll produces the exact deterministic 6 from seedForDoubleSix
        vm2.playMove(Move(0))
        advanceUntilIdle()
        vm2.rollDice()
        advanceUntilIdle()
        assertEquals(6, vm2.uiState.value.diceValue)
        scope2.cancel()
    }

    @Test
    fun killPointB_afterHumanMove_resumesExactTokenPositionsAndTurn() = runTest(mainDispatcher) {
        val seedForSixThenTwo = (1L..500L).first { candidate ->
            val dice = SplitMix64Dice(candidate)
            dice.nextRoll() == 6 && dice.nextRoll() == 2
        }
        val saveFile = File(tempDir.root, "kill_after_move.json")

        val scope1 = CoroutineScope(mainDispatcher + Job())
        val repo1 = DataStoreGameSaveRepository.create(produceFile = { saveFile }, scope = scope1)
        val vm1 = GameViewModel(
            playerConfigs = humanPlayers,
            matchId = 102L,
            seedFactory = { seedForSixThenTwo },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo1,
        )
        vm1.setAutoPlaySingleMove(false)
        vm1.rollDice()
        advanceUntilIdle()
        vm1.playMove(Move(0))
        advanceUntilIdle()
        vm1.rollDice()
        advanceUntilIdle()
        vm1.playMove(Move(0))
        advanceUntilIdle()
        assertEquals(3, vm1.uiState.value.snapshot.tokenSteps[0])
        assertEquals(1, vm1.uiState.value.snapshot.currentSeat)

        // Simulate process kill & restore
        vm1.onAppBackgrounded()
        scope1.cancel()
        advanceUntilIdle()
        val scope2 = CoroutineScope(mainDispatcher + Job())
        val repo2 = DataStoreGameSaveRepository.create(produceFile = { saveFile }, scope = scope2)
        val loaded = repo2.load() as SaveLoadResult.Valid
        val vm2 = GameViewModel(
            playerConfigs = loaded.state.players,
            mode = loaded.state.mode,
            matchId = loaded.state.matchId,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo2,
            initialSave = loaded.state,
        )
        advanceUntilIdle()

        assertEquals(listOf(3, 0, 0, 0, 0, 0, 0, 0), vm2.uiState.value.displayedTokenSteps)
        assertEquals(1, vm2.uiState.value.displayedCurrentSeat)
        assertEquals(GamePhase.AwaitingRoll, vm2.uiState.value.snapshot.phase)
        scope2.cancel()
    }

    @Test
    fun killPointC_duringBotDecisionOrPacingDelay_reschedulesBotWithRestoredRngWithoutReroll() = runTest(mainDispatcher) {
        val seedForTwo = (1L..200L).first { SplitMix64Dice(it).nextRoll() == 2 }
        val saveFile = File(tempDir.root, "kill_during_bot.json")
        val vsBotPlayers = listOf(
            PlayerSetupConfig("You", LudoColor.RED, PlayerController.Human),
            PlayerSetupConfig("Bot 1", LudoColor.GREEN, PlayerController.Bot(BotDifficulty.MEDIUM)),
        )
        // Give bot 2 distinct movable tokens so BotRng is actually used to break/sample Softmax scores!
        val initialBotRngState = 987654321L
        val seedSave = AppSaveState.fromEngine(
            matchId = 103L,
            engineSave = SaveState(
                arms = 4,
                seatArms = intArrayOf(0, 2),
                rules = RulesConfig(),
                tokenSteps = intArrayOf(5, 0, 0, 0, 4, 15, 0, 0),
                currentSeat = 1,
                phase = GamePhase.AwaitingRoll,
                pendingRoll = null,
                consecutiveSixes = 0,
                attemptsLeft = 1,
                finishedSeats = intArrayOf(),
                diceState = seedForTwo,
            ),
            mode = MatchMode.VS_BOTS,
            players = vsBotPlayers,
            botRngStates = listOf(null, initialBotRngState),
            totalTurns = 4,
            totalCaptures = 0,
        )

        // Compute what uninterrupted Medium bot chooses on roll=2 with initialBotRngState
        val refEngine = LudoEngine.restore(seedSave.toEngineSaveState())
        refEngine.roll()
        val refBotRng = BotRng(initialBotRngState)
        val expectedMove = SoftmaxBot(
            includeSafetyAndRisk = true,
            temperature = ludo.ai.AiWeights.DEFAULT.mediumTemperature,
            rng = refBotRng,
        ).chooseMove(refEngine.snapshot(), 2, refEngine.legalMoves())

        val scope1 = CoroutineScope(mainDispatcher + Job())
        val repo1 = DataStoreGameSaveRepository.create(produceFile = { saveFile }, scope = scope1)
        val vm1 = GameViewModel(
            playerConfigs = vsBotPlayers,
            mode = MatchMode.VS_BOTS,
            matchId = 103L,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo1,
            initialSave = seedSave,
        )

        // Advance past bot roll so bot is mid-pacing delay (AwaitingMove, pendingRoll=2)
        advanceTimeBy(testTimings.botRollDelayMs + testTimings.diceRollMs + testTimings.diceSettleMs + 20L)
        runCurrent()
        assertEquals(GamePhase.AwaitingMove, vm1.uiState.value.snapshot.phase)
        assertTrue(vm1.uiState.value.isBotThinking)

        // Kill process mid-bot-pacing-delay!
        vm1.onAppBackgrounded()
        scope1.cancel()
        advanceUntilIdle()

        // Reopen repo from disk and create fresh GameViewModel (resuming mid-bot-turn)
        val scope2 = CoroutineScope(mainDispatcher + Job())
        val repo2 = DataStoreGameSaveRepository.create(produceFile = { saveFile }, scope = scope2)
        val loaded = repo2.load() as SaveLoadResult.Valid
        assertEquals(GamePhase.AwaitingMove, loaded.state.engineSave.phase)
        assertEquals(2, loaded.state.engineSave.pendingRoll)
        assertEquals(initialBotRngState, loaded.state.botRngStates[1])

        val vm2 = GameViewModel(
            playerConfigs = loaded.state.players,
            mode = loaded.state.mode,
            matchId = loaded.state.matchId,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo2,
            initialSave = loaded.state,
        )

        // Bot must reschedule automatically, NOT re-roll, and play exact expectedMove using restored BotRng
        advanceUntilIdle()
        val postBotSteps = vm2.uiState.value.snapshot.tokenSteps
        if (expectedMove.token == 4) {
            assertEquals(6, postBotSteps[4])
            assertEquals(15, postBotSteps[5])
        } else {
            assertEquals(4, postBotSteps[4])
            assertEquals(17, postBotSteps[5])
        }
        assertEquals(0, vm2.uiState.value.snapshot.currentSeat)
        // Updated BotRng state is persisted for future turns
        val postSave = (repo2.load() as SaveLoadResult.Valid).state
        assertEquals(refBotRng.state, postSave.botRngStates[1])
        scope2.cancel()
    }

    @Test
    fun killPointD_midHopAnimation_resumesAuthoritativePostMoveSnapshot() = runTest(mainDispatcher) {
        val seedForFour = (1L..200L).first { SplitMix64Dice(it).nextRoll() == 4 }
        val saveFile = File(tempDir.root, "kill_mid_hop.json")
        val initialMidGame = AppSaveState.fromEngine(
            matchId = 104L,
            engineSave = SaveState(
                arms = 4,
                seatArms = intArrayOf(0, 2),
                rules = RulesConfig(),
                tokenSteps = intArrayOf(1, 0, 0, 0, 0, 0, 0, 0),
                currentSeat = 0,
                phase = GamePhase.AwaitingRoll,
                pendingRoll = null,
                consecutiveSixes = 0,
                attemptsLeft = 1,
                finishedSeats = intArrayOf(),
                diceState = seedForFour,
            ),
            mode = MatchMode.PASS_AND_PLAY,
            players = humanPlayers,
            botRngStates = listOf(null, null),
            totalTurns = 2,
            totalCaptures = 0,
        )

        val scope1 = CoroutineScope(mainDispatcher + Job())
        val repo1 = DataStoreGameSaveRepository.create(produceFile = { saveFile }, scope = scope1)
        val vm1 = GameViewModel(
            playerConfigs = humanPlayers,
            matchId = 104L,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo1,
            initialSave = initialMidGame,
        )
        vm1.setAutoPlaySingleMove(false)
        vm1.rollDice()
        advanceUntilIdle()
        assertEquals(4, vm1.uiState.value.diceValue)

        // Start 4-step hop animation and advance halfway through step 1
        vm1.playMove(Move(0))
        advanceTimeBy(testTimings.stepHopMs / 2)
        runCurrent()
        assertTrue(vm1.uiState.value.isPlayingEvents)
        assertNotNull(vm1.uiState.value.activeHop)

        // Kill process mid-hop!
        vm1.onAppBackgrounded()
        scope1.cancel()
        advanceUntilIdle()

        // Reopen repo & resume: durable write already completed before animation started, so token 0 is at steps=5!
        val scope2 = CoroutineScope(mainDispatcher + Job())
        val repo2 = DataStoreGameSaveRepository.create(produceFile = { saveFile }, scope = scope2)
        val loaded = repo2.load() as SaveLoadResult.Valid
        val vm2 = GameViewModel(
            playerConfigs = loaded.state.players,
            mode = loaded.state.mode,
            matchId = loaded.state.matchId,
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            reduceMotionTimings = testTimings,
            saveRepository = repo2,
            initialSave = loaded.state,
        )
        advanceUntilIdle()

        assertEquals(5, vm2.uiState.value.displayedTokenSteps[0])
        assertEquals(1, vm2.uiState.value.displayedCurrentSeat)
        assertEquals(3, vm2.uiState.value.totalTurns)
        scope2.cancel()
    }
}
