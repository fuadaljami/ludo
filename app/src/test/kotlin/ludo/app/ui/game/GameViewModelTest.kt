package ludo.app.ui.game

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import ludo.app.data.GameSaveRecord
import ludo.app.data.InMemoryGameSaveRepository
import ludo.app.model.BotDifficulty
import ludo.app.model.LudoColor
import ludo.app.model.MatchMode
import ludo.app.model.PlayerController
import ludo.app.model.PlayerSetupConfig
import ludo.engine.BoardSpec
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
        // Find a seed where seat 0 rolls 6 (4 yard tokens at steps=0 -> auto-plays Move(0)),
        // then rolls 6 again (1 token at steps=1, 3 at steps=0 -> distinct steps, waits for human!).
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
        )

        // Roll 6 with all 4 tokens at steps=0: input locks during playback, then same-steps auto-play moves token 0!
        vm.rollDice()
        assertTrue(vm.uiState.value.isInputLocked)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.displayedTokenSteps[0])
        assertEquals(GamePhase.AwaitingRoll, vm.uiState.value.snapshot.phase)
        assertEquals(0, vm.uiState.value.snapshot.currentSeat)

        // Bonus roll is also 6: now token 0 is at steps=1 and tokens 1..3 are at steps=0 (distinct steps!)
        // so auto-play must NOT fire and UI waits for human choice.
        vm.rollDice()
        advanceUntilIdle()
        val stateAfterSecondSix = vm.uiState.value
        assertEquals(GamePhase.AwaitingMove, stateAfterSecondSix.snapshot.phase)
        assertEquals(4, stateAfterSecondSix.snapshot.legalMoves.size)
        assertFalse(stateAfterSecondSix.isInputLocked)

        // Manually pick Move(1)
        vm.playMove(Move(1))
        assertTrue(vm.uiState.value.isInputLocked)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.displayedTokenSteps[1])
        assertEquals(vm.uiState.value.snapshot.tokenSteps, vm.uiState.value.displayedTokenSteps)
    }

    @Test
    fun autoPlayTriggersWhenMultipleLegalTokensShareSamePositiveSteps() = runTest(mainDispatcher) {
        val seedForThree = (1L..100L).first { SplitMix64Dice(it).nextRoll() == 3 }
        val repo = InMemoryGameSaveRepository()
        val initialSave = GameSaveRecord(
            engineSave = SaveState(
                arms = 4,
                seatArms = intArrayOf(0, 2),
                rules = RulesConfig(),
                tokenSteps = intArrayOf(
                    12, 0, 12, 0, // seat 0: tokens 0 & 2 stacked at steps=12!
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
            saveRepository = repo,
            initialSave = initialSave,
        )

        advanceUntilIdle()
        // Both legal tokens (Move(0), Move(2)) share steps=12 -> auto-plays lowest token ID (Move(0)) -> steps=15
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
        )
        vm.setAutoPlaySingleMove(false)

        // First roll = 6
        vm.rollDice()
        advanceUntilIdle()
        assertEquals(6, vm.uiState.value.diceValue)
        vm.playMove(Move(0))
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.displayedTokenSteps[0])

        // Second roll is 2..5 -> only token 0 is movable
        vm.rollDice()
        advanceUntilIdle()
        val roll2 = vm.uiState.value.diceValue!!
        assertTrue(roll2 in 2..5)
        assertEquals(listOf(Move(0)), vm.uiState.value.snapshot.legalMoves)

        // Start playMove(Move(0)) and advance partway to observe mid-hop animation, then background
        vm.playMove(Move(0))
        advanceTimeBy(testTimings.stepHopMs / 2)
        assertTrue(vm.uiState.value.isPlayingEvents)

        // Backgrounding mid-animation must fast-forward immediately to target snapshot
        vm.onAppBackgrounded()
        assertFalse(vm.uiState.value.isPlayingEvents)
        assertEquals(null, vm.uiState.value.activeHop)
        assertEquals(1 + roll2, vm.uiState.value.displayedTokenSteps[0])
        assertEquals(vm.uiState.value.snapshot.tokenSteps, vm.uiState.value.displayedTokenSteps)
        assertEquals(vm.uiState.value.snapshot.currentSeat, vm.uiState.value.displayedCurrentSeat)
    }

    @Test
    fun fullTwoPlayerMatch_playsToCompletion_andClearsSaveOnGameOver() = runTest(mainDispatcher) {
        val repo = InMemoryGameSaveRepository()
        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            seedFactory = { 12345L },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            saveRepository = repo,
        )
        vm.setReduceMotion(true)

        // First roll persists state immediately
        vm.rollDice()
        advanceUntilIdle()
        assertNotNull(repo.load())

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
        assertNull("Save repository must be cleared on GameOver", repo.load())

        val results = vm.buildMatchResults()
        assertEquals(2, results.standings.size)
        assertEquals(1, results.standings[0].rank)
        assertEquals(4, results.standings[0].finishedCount)
    }

    @Test
    fun botTurns_respectPacingDelay_pauseSafety_andPersistenceSync() = runTest(mainDispatcher) {
        val seedForSix = (1L..50L).first { SplitMix64Dice(it).nextRoll() == 6 }
        val repo = InMemoryGameSaveRepository()
        val vsBotPlayers = listOf(
            PlayerSetupConfig("You", LudoColor.RED, PlayerController.Human),
            PlayerSetupConfig("Bot 1", LudoColor.GREEN, PlayerController.Bot(BotDifficulty.MEDIUM)),
        )
        // Put Seat 1 (Bot) directly in AwaitingRoll so we observe bot roll + pacing delay + pause safety
        val initialSave = GameSaveRecord(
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
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
            saveRepository = repo,
            initialSave = initialSave,
        )

        // Human input must be locked during bot turn
        assertTrue(vm.uiState.value.isInputLocked)
        assertFalse(vm.uiState.value.canRoll)

        // Advance past botRollDelayMs + diceRollMs + diceSettleMs so bot enters AwaitingMove pacing delay
        advanceTimeBy(testTimings.botRollDelayMs + testTimings.diceRollMs + testTimings.diceSettleMs + 20L)
        runCurrent()
        assertEquals(GamePhase.AwaitingMove, vm.uiState.value.snapshot.phase)
        assertEquals(1, vm.uiState.value.snapshot.currentSeat)
        assertEquals(6, vm.uiState.value.snapshot.pendingRoll)
        assertTrue(vm.uiState.value.isBotThinking)

        // Save repository must already reflect AwaitingMove with pendingRoll=6 before bot moves
        val savedMidTurn = repo.load()
        assertNotNull(savedMidTurn)
        assertEquals(GamePhase.AwaitingMove, savedMidTurn!!.engineSave.phase)
        assertEquals(6, savedMidTurn.engineSave.pendingRoll)

        // Pause mid-pacing delay: bot must NOT commit move even after pacing delay passes
        vm.setPaused(true)
        advanceTimeBy(testTimings.botMoveDelayMs + 200L)
        runCurrent()
        assertEquals(0, vm.uiState.value.snapshot.tokenSteps[4])
        assertEquals(vm.uiState.value.snapshot.tokenSteps, repo.load()!!.engineSave.tokenSteps.toList())

        // Unpause: bot finishes pacing and plays move (exits token 4 -> steps=1)
        vm.setPaused(false)
        advanceTimeBy(testTimings.botMoveDelayMs + 50L)
        runCurrent()
        assertEquals(1, vm.uiState.value.snapshot.tokenSteps[4])
        assertEquals(1, repo.load()!!.engineSave.tokenSteps[4])
    }

    @Test
    fun botVsBotMatch_playsToCompletionCleanly() = runTest(mainDispatcher) {
        val repo = InMemoryGameSaveRepository()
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
            saveRepository = repo,
        )
        vm.setReduceMotion(true)
        advanceUntilIdle()

        assertEquals(GamePhase.GameOver, vm.uiState.value.snapshot.phase)
        assertTrue(vm.uiState.value.showResults)
        assertNull(repo.load())
    }
}
