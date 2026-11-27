package ludo.app.ui.game

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.security.SecureRandom
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ludo.app.model.AnimationSpeed
import ludo.app.model.LudoColor
import ludo.app.model.MatchResultsNav
import ludo.app.model.PlayerSetupConfig
import ludo.app.model.PlayerStandingNav
import ludo.app.model.PlayerUiInfo
import ludo.app.ui.board.BoardGeometry
import ludo.app.ui.board.TapResolution
import ludo.app.ui.board.TokenHopAnimation
import ludo.app.ui.board.computeRenderedTokens
import ludo.app.ui.board.resolveTap
import ludo.app.ui.board.toTapCandidates
import ludo.engine.BoardSpec
import ludo.engine.BonusReason
import ludo.engine.GameEvent
import ludo.engine.GamePhase
import ludo.engine.GameSnapshot
import ludo.engine.LudoEngine
import ludo.engine.Move
import ludo.engine.RulesConfig
import ludo.engine.SplitMix64Dice
import ludo.engine.defaultSeatArms

data class CaptureEffectUi(
    val absSquare: Int,
    val victimSeat: Int,
)

data class AnimationTimings(
    val diceRollMs: Long,
    val diceSettleMs: Long,
    val yardExitMs: Long,
    val stepHopMs: Long,
    val hopFrames: Int,
    val captureMs: Long,
    val finishCueMs: Long,
    val bonusCueMs: Long,
    val noMoveCueMs: Long,
    val forfeitCueMs: Long,
    val victoryCueMs: Long,
    val autoPlayDelayMs: Long,
) {
    companion object {
        val Normal = AnimationTimings(
            diceRollMs = 280L,
            diceSettleMs = 110L,
            yardExitMs = 200L,
            stepHopMs = 135L,
            hopFrames = 8,
            captureMs = 260L,
            finishCueMs = 220L,
            bonusCueMs = 240L,
            noMoveCueMs = 260L,
            forfeitCueMs = 420L,
            victoryCueMs = 360L,
            autoPlayDelayMs = 240L,
        )

        val Fast = AnimationTimings(
            diceRollMs = 140L,
            diceSettleMs = 55L,
            yardExitMs = 100L,
            stepHopMs = 68L,
            hopFrames = 5,
            captureMs = 130L,
            finishCueMs = 110L,
            bonusCueMs = 120L,
            noMoveCueMs = 130L,
            forfeitCueMs = 210L,
            victoryCueMs = 180L,
            autoPlayDelayMs = 120L,
        )
    }
}

data class GameUiState(
    val players: List<PlayerUiInfo>,
    val snapshot: GameSnapshot,
    val displayedTokenSteps: List<Int>,
    val displayedCurrentSeat: Int,
    val displayedFinishedSeats: List<Int>,
    val diceValue: Int? = null,
    val isRollingDice: Boolean = false,
    val isPlayingEvents: Boolean = false,
    val isAutoPlaying: Boolean = false,
    val activeHop: TokenHopAnimation? = null,
    val captureEffect: CaptureEffectUi? = null,
    val statusBanner: String = "",
    val disambiguation: TapResolution.Disambiguate? = null,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    val autoPlaySingleMove: Boolean = true,
    val reduceMotion: Boolean = false,
    val isPaused: Boolean = false,
    val showResults: Boolean = false,
    val totalTurns: Int = 1,
    val totalCaptures: Int = 0,
) {
    val isInputLocked: Boolean
        get() = isPlayingEvents || isAutoPlaying || isPaused || showResults || snapshot.phase == GamePhase.GameOver

    val canRoll: Boolean
        get() = !isInputLocked && snapshot.phase == GamePhase.AwaitingRoll

    val canSelectToken: Boolean
        get() = !isInputLocked && snapshot.phase == GamePhase.AwaitingMove

    val activePlayer: PlayerUiInfo
        get() = players[displayedCurrentSeat]
}

private data class PlaybackBatch(
    val events: List<GameEvent>,
    val targetSnapshot: GameSnapshot,
    val turnDelta: Int = events.count { it is GameEvent.TurnPassed },
    val captureDelta: Int = events.count { it is GameEvent.TokenCaptured },
)

private data class EngineStepResult(
    val events: List<GameEvent>,
    val snapshot: GameSnapshot,
)

/**
 * Owns [LudoEngine] for a local Pass-and-Play match, runs all engine calls off the main thread,
 * exposes an immutable [StateFlow]<[GameUiState]>, and plays [GameEvent] lists through a single
 * coroutine event-queue player.
 */
class GameViewModel(
    private val playerConfigs: List<PlayerSetupConfig>,
    private val rules: RulesConfig = RulesConfig(),
    private val seedFactory: () -> Long = { SecureRandom().nextLong() },
    private val engineDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val normalTimings: AnimationTimings = AnimationTimings.Normal,
    private val fastTimings: AnimationTimings = AnimationTimings.Fast,
    initialReduceMotion: Boolean = false,
) : ViewModel() {

    private val boardSpec = BoardSpec(4)
    private val seatArms = defaultSeatArms(boardSpec.arms, playerConfigs.size)
    private val players: List<PlayerUiInfo> = playerConfigs.mapIndexed { seat, config ->
        PlayerUiInfo(
            seat = seat,
            arm = seatArms[seat],
            name = config.name.ifBlank { "Player ${seat + 1}" },
            color = config.color,
        )
    }

    private val engineMutex = Mutex()
    private var engine: LudoEngine = createEngine()

    private val playbackChannel = Channel<PlaybackBatch>(Channel.UNLIMITED)
    private var activePlaybackJob: Job? = null
    private var autoPlayJob: Job? = null
    private var isInForeground: Boolean = true
    private var engineActionInFlight: Boolean = false
    private var latestSnapshot: GameSnapshot = engine.snapshot()
    private var pendingTurnDelta: Int = 0
    private var pendingCaptureDelta: Int = 0

    private val _uiState = MutableStateFlow(
        initialUiState(latestSnapshot, initialReduceMotion)
    )
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    init {
        startEventQueuePlayer()
    }

    private fun createEngine(): LudoEngine =
        LudoEngine(
            board = boardSpec,
            seatArms = seatArms,
            rules = rules,
            dice = SplitMix64Dice(seedFactory()),
        )

    private fun initialUiState(snapshot: GameSnapshot, reduceMotion: Boolean): GameUiState =
        GameUiState(
            players = players,
            snapshot = snapshot,
            displayedTokenSteps = snapshot.tokenSteps,
            displayedCurrentSeat = snapshot.currentSeat,
            displayedFinishedSeats = snapshot.finishedSeats,
            statusBanner = "${players[snapshot.currentSeat].name}'s turn — Roll the dice",
            reduceMotion = reduceMotion,
        )

    private fun startEventQueuePlayer() {
        viewModelScope.launch {
            for (batch in playbackChannel) {
                latestSnapshot = batch.targetSnapshot
                pendingTurnDelta = batch.turnDelta
                pendingCaptureDelta = batch.captureDelta
                val state = _uiState.value
                if (!isInForeground || state.reduceMotion) {
                    applySnapshotImmediately(batch.targetSnapshot, extractLastDice(batch.events))
                } else {
                    val job = launch {
                        playBatch(batch)
                    }
                    activePlaybackJob = job
                    job.join()
                    if (activePlaybackJob === job) {
                        activePlaybackJob = null
                    }
                }
                maybeScheduleAutoPlay()
            }
        }
    }

    fun rollDice() {
        val current = _uiState.value
        if (!current.canRoll || engineActionInFlight) return
        engineActionInFlight = true
        autoPlayJob?.cancel()
        autoPlayJob = null

        _uiState.update { it.copy(disambiguation = null, isPlayingEvents = true) }

        viewModelScope.launch {
            try {
                val result = withContext(engineDispatcher) {
                    engineMutex.withLock {
                        val events = engine.roll()
                        EngineStepResult(events, engine.snapshot())
                    }
                }
                playbackChannel.send(PlaybackBatch(result.events, result.snapshot))
            } finally {
                engineActionInFlight = false
            }
        }
    }

    fun onBoardTap(
        pointPx: Offset,
        geometry: BoardGeometry,
        touchRadiusPx: Float,
        disambiguationDeltaPx: Float,
    ) {
        val current = _uiState.value
        if (!current.canSelectToken || engineActionInFlight) return

        val legalSet = current.snapshot.legalMoves.mapTo(HashSet(current.snapshot.legalMoves.size)) { it.token }
        val renderedTokens = computeRenderedTokens(
            geometry = geometry,
            seatArms = current.snapshot.seatArms,
            displayedTokenSteps = current.displayedTokenSteps,
            legalTokens = legalSet,
            activeHop = current.activeHop,
        )
        val candidates = renderedTokens.toTapCandidates()

        when (val resolution = resolveTap(candidates, pointPx, touchRadiusPx, disambiguationDeltaPx)) {
            TapResolution.None -> {
                if (current.disambiguation != null) {
                    _uiState.update { it.copy(disambiguation = null) }
                }
            }
            is TapResolution.Pick -> {
                _uiState.update { it.copy(disambiguation = null) }
                playMove(Move(resolution.token))
            }
            is TapResolution.Disambiguate -> {
                _uiState.update { it.copy(disambiguation = resolution) }
            }
        }
    }

    fun dismissDisambiguation() {
        _uiState.update { it.copy(disambiguation = null) }
    }

    fun playMove(move: Move) {
        val current = _uiState.value
        if (current.isPaused || current.showResults || current.isPlayingEvents || engineActionInFlight) return
        if (current.snapshot.phase != GamePhase.AwaitingMove) return

        engineActionInFlight = true
        autoPlayJob?.cancel()
        autoPlayJob = null
        _uiState.update { it.copy(disambiguation = null, isAutoPlaying = false, isPlayingEvents = true) }

        viewModelScope.launch {
            try {
                val result = withContext(engineDispatcher) {
                    engineMutex.withLock {
                        val events = engine.play(move)
                        EngineStepResult(events, engine.snapshot())
                    }
                }
                playbackChannel.send(PlaybackBatch(result.events, result.snapshot))
            } finally {
                engineActionInFlight = false
            }
        }
    }

    fun setPaused(paused: Boolean) {
        if (paused) {
            autoPlayJob?.cancel()
            autoPlayJob = null
            _uiState.update { it.copy(isPaused = true, isAutoPlaying = false, disambiguation = null) }
        } else {
            _uiState.update { it.copy(isPaused = false) }
            maybeScheduleAutoPlay()
        }
    }

    fun setAnimationSpeed(speed: AnimationSpeed) {
        _uiState.update { it.copy(animationSpeed = speed) }
    }

    fun setAutoPlaySingleMove(enabled: Boolean) {
        _uiState.update { it.copy(autoPlaySingleMove = enabled) }
        if (enabled) {
            maybeScheduleAutoPlay()
        } else {
            autoPlayJob?.cancel()
            autoPlayJob = null
            _uiState.update { it.copy(isAutoPlaying = false) }
        }
    }

    fun setReduceMotion(reduceMotion: Boolean) {
        _uiState.update { it.copy(reduceMotion = reduceMotion) }
    }

    fun restartMatch() {
        autoPlayJob?.cancel()
        autoPlayJob = null
        activePlaybackJob?.cancel()
        activePlaybackJob = null
        while (playbackChannel.tryReceive().isSuccess) {
            // Drain any pending event batches from the prior match.
        }

        viewModelScope.launch {
            val freshSnapshot = withContext(engineDispatcher) {
                engineMutex.withLock {
                    engine = createEngine()
                    engine.snapshot()
                }
            }
            latestSnapshot = freshSnapshot
            val prev = _uiState.value
            _uiState.value = initialUiState(freshSnapshot, prev.reduceMotion).copy(
                animationSpeed = prev.animationSpeed,
                autoPlaySingleMove = prev.autoPlaySingleMove,
            )
        }
    }

    fun onAppBackgrounded() {
        isInForeground = false
        autoPlayJob?.cancel()
        autoPlayJob = null
        val job = activePlaybackJob
        if (job != null && job.isActive) {
            job.cancel()
            activePlaybackJob = null
        }
        fastForwardToLatestSnapshot()
    }

    fun onAppForegrounded() {
        isInForeground = true
        fastForwardToLatestSnapshot()
        maybeScheduleAutoPlay()
    }

    fun buildMatchResults(): MatchResultsNav {
        val snap = _uiState.value.snapshot
        val orderedSeats = buildList {
            addAll(snap.finishedSeats)
            for (seat in players.indices) {
                if (seat !in snap.finishedSeats) add(seat)
            }
        }
        val standings = orderedSeats.mapIndexed { index, seat ->
            val player = players[seat]
            PlayerStandingNav(
                seat = seat,
                rank = index + 1,
                name = player.name,
                color = player.color,
                finishedCount = snap.perSeatFinishedCounts[seat],
            )
        }
        return MatchResultsNav(
            players = playerConfigs,
            standings = standings,
            totalTurns = _uiState.value.totalTurns,
            totalCaptures = _uiState.value.totalCaptures,
        )
    }

    private fun currentTimings(): AnimationTimings =
        when (_uiState.value.animationSpeed) {
            AnimationSpeed.NORMAL -> normalTimings
            AnimationSpeed.FAST -> fastTimings
        }

    private suspend fun playBatch(batch: PlaybackBatch) {
        val workingSteps = _uiState.value.displayedTokenSteps.toMutableList()
        var currentSeat = _uiState.value.displayedCurrentSeat
        val finishedSeats = _uiState.value.displayedFinishedSeats.toMutableList()

        _uiState.update {
            it.copy(
                snapshot = batch.targetSnapshot,
                isPlayingEvents = true,
                disambiguation = null,
            )
        }

        try {
            for (event in batch.events) {
                val timings = currentTimings()
                when (event) {
                    is GameEvent.DiceRolled -> {
                        val spinSteps = 4
                        val stepDelay = (timings.diceRollMs / spinSteps).coerceAtLeast(0L)
                        for (frame in 0 until spinSteps) {
                            val previewFace = ((event.value + frame) % 6) + 1
                            _uiState.update {
                                it.copy(
                                    isRollingDice = true,
                                    diceValue = previewFace,
                                    statusBanner = "${players[event.seat].name} rolling...",
                                )
                            }
                            if (stepDelay > 0L) delay(stepDelay)
                        }
                        _uiState.update {
                            it.copy(
                                isRollingDice = false,
                                diceValue = event.value,
                                statusBanner = "${players[event.seat].name} rolled ${event.value}",
                            )
                        }
                        if (timings.diceSettleMs > 0L) delay(timings.diceSettleMs)
                    }

                    is GameEvent.TokenLeftYard -> {
                        val seat = event.token / 4
                        _uiState.update {
                            it.copy(statusBanner = "${players[seat].name} deployed a token")
                        }
                        animateSingleStep(
                            token = event.token,
                            fromStep = 0,
                            toStep = 1,
                            durationMs = timings.yardExitMs,
                            frames = timings.hopFrames,
                        )
                        workingSteps[event.token] = 1
                        _uiState.update {
                            it.copy(
                                displayedTokenSteps = workingSteps.toList(),
                                activeHop = null,
                            )
                        }
                    }

                    is GameEvent.TokenMoved -> {
                        for (step in event.fromSteps until event.toSteps) {
                            animateSingleStep(
                                token = event.token,
                                fromStep = step,
                                toStep = step + 1,
                                durationMs = timings.stepHopMs,
                                frames = timings.hopFrames,
                            )
                            workingSteps[event.token] = step + 1
                            _uiState.update {
                                it.copy(
                                    displayedTokenSteps = workingSteps.toList(),
                                    activeHop = null,
                                )
                            }
                        }
                    }

                    is GameEvent.TokenCaptured -> {
                        pendingCaptureDelta = (pendingCaptureDelta - 1).coerceAtLeast(0)
                        val victimSeat = event.victim / 4
                        val attackerSeat = event.by / 4
                        workingSteps[event.victim] = 0
                        _uiState.update {
                            it.copy(
                                displayedTokenSteps = workingSteps.toList(),
                                captureEffect = CaptureEffectUi(event.absSquare, victimSeat),
                                totalCaptures = it.totalCaptures + 1,
                                statusBanner = "${players[attackerSeat].name} captured ${players[victimSeat].name}!",
                            )
                        }
                        if (timings.captureMs > 0L) delay(timings.captureMs)
                        _uiState.update { it.copy(captureEffect = null) }
                    }

                    is GameEvent.TokenFinished -> {
                        val seat = event.token / 4
                        _uiState.update {
                            it.copy(statusBanner = "${players[seat].name} reached Home!")
                        }
                        if (timings.finishCueMs > 0L) delay(timings.finishCueMs)
                    }

                    is GameEvent.BonusRoll -> {
                        val reasonLabel = when (event.reason) {
                            BonusReason.SIX -> "Rolled 6"
                            BonusReason.CAPTURE -> "Capture"
                            BonusReason.FINISH -> "Home Finish"
                        }
                        _uiState.update {
                            it.copy(statusBanner = "${players[event.seat].name}: Bonus roll! ($reasonLabel)")
                        }
                        if (timings.bonusCueMs > 0L) delay(timings.bonusCueMs)
                    }

                    is GameEvent.NoLegalMove -> {
                        _uiState.update {
                            it.copy(statusBanner = "${players[event.seat].name}: No legal move")
                        }
                        if (timings.noMoveCueMs > 0L) delay(timings.noMoveCueMs)
                    }

                    is GameEvent.TurnForfeited -> {
                        _uiState.update {
                            it.copy(statusBanner = "${players[event.seat].name}: Three 6s — Turn forfeited!")
                        }
                        if (timings.forfeitCueMs > 0L) delay(timings.forfeitCueMs)
                    }

                    is GameEvent.TurnPassed -> {
                        pendingTurnDelta = (pendingTurnDelta - 1).coerceAtLeast(0)
                        currentSeat = event.toSeat
                        _uiState.update {
                            it.copy(
                                displayedCurrentSeat = currentSeat,
                                totalTurns = it.totalTurns + 1,
                                statusBanner = "${players[currentSeat].name}'s turn — Roll the dice",
                            )
                        }
                    }

                    is GameEvent.SeatFinished -> {
                        if (event.seat !in finishedSeats) {
                            finishedSeats.add(event.seat)
                        }
                        _uiState.update {
                            it.copy(
                                displayedFinishedSeats = finishedSeats.toList(),
                                statusBanner = "${players[event.seat].name} finished #${event.rank}!",
                            )
                        }
                        if (timings.finishCueMs > 0L) delay(timings.finishCueMs)
                    }

                    is GameEvent.GameOver -> {
                        _uiState.update {
                            it.copy(
                                statusBanner = "${players[event.winnerSeat].name} wins!",
                            )
                        }
                        if (timings.victoryCueMs > 0L) delay(timings.victoryCueMs)
                    }
                }
            }

            pendingTurnDelta = 0
            pendingCaptureDelta = 0
            _uiState.update {
                it.copy(
                    snapshot = batch.targetSnapshot,
                    displayedTokenSteps = batch.targetSnapshot.tokenSteps,
                    displayedCurrentSeat = batch.targetSnapshot.currentSeat,
                    displayedFinishedSeats = batch.targetSnapshot.finishedSeats,
                    isRollingDice = false,
                    isPlayingEvents = false,
                    activeHop = null,
                    captureEffect = null,
                    showResults = batch.targetSnapshot.phase == GamePhase.GameOver,
                    statusBanner = settledBanner(batch.targetSnapshot),
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        }
    }

    private suspend fun animateSingleStep(
        token: Int,
        fromStep: Int,
        toStep: Int,
        durationMs: Long,
        frames: Int,
    ) {
        if (durationMs <= 0L || frames <= 1) {
            _uiState.update {
                it.copy(activeHop = TokenHopAnimation(token, fromStep, toStep, 1f))
            }
            return
        }
        val frameDelay = (durationMs / frames).coerceAtLeast(1L)
        for (i in 1..frames) {
            val progress = i.toFloat() / frames.toFloat()
            _uiState.update {
                it.copy(activeHop = TokenHopAnimation(token, fromStep, toStep, progress))
            }
            delay(frameDelay)
        }
    }

    private fun fastForwardToLatestSnapshot() {
        val snap = latestSnapshot
        val current = _uiState.value
        val needsReconcile = current.isPlayingEvents ||
            current.isRollingDice ||
            current.activeHop != null ||
            current.captureEffect != null ||
            current.displayedTokenSteps != snap.tokenSteps ||
            current.displayedCurrentSeat != snap.currentSeat ||
            current.displayedFinishedSeats != snap.finishedSeats ||
            (snap.phase == GamePhase.GameOver && !current.showResults)

        if (!needsReconcile) return

        val turnDelta = pendingTurnDelta
        val captureDelta = pendingCaptureDelta
        pendingTurnDelta = 0
        pendingCaptureDelta = 0

        _uiState.update {
            it.copy(
                snapshot = snap,
                displayedTokenSteps = snap.tokenSteps,
                displayedCurrentSeat = snap.currentSeat,
                displayedFinishedSeats = snap.finishedSeats,
                diceValue = snap.pendingRoll ?: it.diceValue,
                isRollingDice = false,
                isPlayingEvents = false,
                isAutoPlaying = false,
                activeHop = null,
                captureEffect = null,
                disambiguation = null,
                showResults = snap.phase == GamePhase.GameOver,
                totalTurns = it.totalTurns + turnDelta,
                totalCaptures = it.totalCaptures + captureDelta,
                statusBanner = settledBanner(snap),
            )
        }
    }

    private fun applySnapshotImmediately(snapshot: GameSnapshot, lastDice: Int?) {
        val turnDelta = pendingTurnDelta
        val captureDelta = pendingCaptureDelta
        pendingTurnDelta = 0
        pendingCaptureDelta = 0

        _uiState.update {
            it.copy(
                snapshot = snapshot,
                displayedTokenSteps = snapshot.tokenSteps,
                displayedCurrentSeat = snapshot.currentSeat,
                displayedFinishedSeats = snapshot.finishedSeats,
                diceValue = snapshot.pendingRoll ?: lastDice ?: it.diceValue,
                isRollingDice = false,
                isPlayingEvents = false,
                isAutoPlaying = false,
                activeHop = null,
                captureEffect = null,
                disambiguation = null,
                showResults = snapshot.phase == GamePhase.GameOver,
                totalTurns = it.totalTurns + turnDelta,
                totalCaptures = it.totalCaptures + captureDelta,
                statusBanner = settledBanner(snapshot),
            )
        }
    }

    private fun maybeScheduleAutoPlay() {
        val current = _uiState.value
        if (!isInForeground) return
        if (!current.autoPlaySingleMove || current.isPaused || current.isPlayingEvents || current.showResults) return
        val snap = current.snapshot
        if (snap.phase != GamePhase.AwaitingMove || snap.legalMoves.size != 1) return
        if (autoPlayJob?.isActive == true) return

        val singleMove = snap.legalMoves.single()
        val delayMs = if (current.reduceMotion) 0L else currentTimings().autoPlayDelayMs

        autoPlayJob = viewModelScope.launch {
            _uiState.update { it.copy(isAutoPlaying = true) }
            if (delayMs > 0L) delay(delayMs)
            val latest = _uiState.value
            if (isInForeground &&
                !latest.isPaused &&
                latest.autoPlaySingleMove &&
                latest.snapshot.phase == GamePhase.AwaitingMove &&
                latest.snapshot.legalMoves == listOf(singleMove)
            ) {
                _uiState.update { it.copy(isAutoPlaying = false) }
                playMove(singleMove)
            } else {
                _uiState.update { it.copy(isAutoPlaying = false) }
            }
        }
    }

    private fun settledBanner(snapshot: GameSnapshot): String =
        when (snapshot.phase) {
            GamePhase.AwaitingRoll -> "${players[snapshot.currentSeat].name}'s turn — Roll the dice"
            GamePhase.AwaitingMove -> "${players[snapshot.currentSeat].name} rolled ${snapshot.pendingRoll} — Choose a token"
            GamePhase.GameOver -> {
                val winner = snapshot.finishedSeats.firstOrNull() ?: snapshot.currentSeat
                "${players[winner].name} wins!"
            }
        }

    private fun extractLastDice(events: List<GameEvent>): Int? =
        events.filterIsInstance<GameEvent.DiceRolled>().lastOrNull()?.value
}
