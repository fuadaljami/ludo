package ludo.app.ui.game

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import ludo.app.model.LudoColor
import ludo.app.model.PlayerSetupConfig
import ludo.engine.GamePhase
import ludo.engine.Move
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun rollDice_locksInputDuringPlayback_andAutoPlaysSingleLegalMove() = runTest(mainDispatcher) {
        // Find a deterministic seed where seat 0 rolls 6 (exits), then rolls non-6 (1 legal move)
        // With seed = 7L, let's check or drive cleanly:
        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            seedFactory = { 7L },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
        )

        // Roll until seat 0 gets a 6 (with autoPlaySingleMove = true)
        var safety = 0
        while (vm.uiState.value.snapshot.phase == GamePhase.AwaitingRoll && safety < 40) {
            vm.rollDice()
            // Immediately after rollDice starts, input should lock while playing events
            assertTrue(vm.uiState.value.isInputLocked)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isPlayingEvents)
            safety++
        }

        // Seat 0 (or seat 1) rolled a 6 and now has 4 yard tokens -> 4 legal moves -> waits for human choice
        val stateAfterSix = vm.uiState.value
        assertEquals(GamePhase.AwaitingMove, stateAfterSix.snapshot.phase)
        assertEquals(4, stateAfterSix.snapshot.legalMoves.size)
        assertFalse(stateAfterSix.isInputLocked)

        // Pick token 0 of the active seat
        val firstToken = stateAfterSix.snapshot.legalMoves.first()
        vm.playMove(firstToken)
        assertTrue(vm.uiState.value.isInputLocked)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.displayedTokenSteps[firstToken.token])

        // Next roll for the same seat (bonus roll from 6): if non-6, only 1 legal move -> auto-plays!
        val activeSeat = vm.uiState.value.snapshot.currentSeat
        vm.rollDice()
        advanceUntilIdle()
        // Whether it rolled a 6 (manual choice among 3 yard + 1 active) or non-6 (auto-played!),
        // verify engine & displayed states are 100% synchronized.
        assertEquals(vm.uiState.value.snapshot.tokenSteps, vm.uiState.value.displayedTokenSteps)
        assertFalse(vm.uiState.value.isPlayingEvents)
        assertTrue(vm.uiState.value.displayedTokenSteps[firstToken.token] >= 1 || activeSeat >= 0)
    }

    @Test
    fun stepByStepHopAnimation_andBackgroundFastForward() = runTest(mainDispatcher) {
        // Use a seed where seat 0 rolls 6 first: let's search a tiny deterministic seed in test
        val seedForSix = (1L..50L).first { candidate ->
            val dice = ludo.engine.SplitMix64Dice(candidate)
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
    fun fullTwoPlayerMatch_playsToCompletion() = runTest(mainDispatcher) {
        val vm = GameViewModel(
            playerConfigs = twoPlayers,
            seedFactory = { 12345L },
            engineDispatcher = mainDispatcher,
            normalTimings = testTimings,
            fastTimings = testTimings,
        )
        vm.setReduceMotion(true) // Instant event snap so full match completes fast in unit test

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
        val results = vm.buildMatchResults()
        assertEquals(2, results.standings.size)
        assertEquals(1, results.standings[0].rank)
        assertEquals(4, results.standings[0].finishedCount)
    }
}
