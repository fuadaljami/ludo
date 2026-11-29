package ludo.app.ui.game

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.security.SecureRandom
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.random.Random
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ludo.ai.AiTier
import ludo.ai.AiWeights
import ludo.ai.Bot
import ludo.ai.BotRng
import ludo.ai.HardBot
import ludo.ai.SoftmaxBot
import ludo.ai.createBot
import ludo.app.audio.HapticFeedbackPlayer
import ludo.app.audio.NoOpHapticFeedbackPlayer
import ludo.app.audio.NoOpSoundPlayer
import ludo.app.audio.SoundEffect
import ludo.app.audio.SoundPlayer
import ludo.app.data.AppSaveState
import ludo.app.data.GameSaveRepository
import ludo.app.data.InMemorySettingsRepository
import ludo.app.data.SaveLoadResult
import ludo.app.data.SettingsRepository
import ludo.app.model.AnimationSpeed
import ludo.app.model.AppSettings
import ludo.app.model.AvatarStyle
import ludo.app.model.BoardTheme
import ludo.app.model.MatchMode
import ludo.app.model.MatchResultsNav
import ludo.app.model.PlayerController
import ludo.app.model.PlayerSetupConfig
import ludo.app.model.PlayerStandingNav
import ludo.app.model.PlayerUiInfo
import ludo.app.model.possessiveTurnLabel
import ludo.app.model.winBannerLabel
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
    val id: Long = 0L,
)

data class HomeFinishEffectUi(
    val arm: Int,
    val id: Long,
)

enum class PlayerReaction(val emojis: List<String>) {
    CAPTURED_VICTIM(listOf("😭", "😡")),
    CAPTURED_ATTACKER(listOf("😎", "😂")),
    PAWN_HOME(listOf("🥳", "👑")),
    ROLLED_SIX(listOf("🔥", "🤩")),
}

data class PlayerReactionUi(
    val seat: Int,
    val reaction: PlayerReaction,
    val emoji: String = reaction.emojis.first(),
    val id: Long,
)

data class RecentRollUi(
    val seat: Int,
    val value: Int,
    val id: Long,
)

/**
 * Computes the current leader seat deterministically:
 * 1) highest number of tokens home (`perSeatFinishedCounts[seat]`),
 * 2) highest total steps progressed across all 4 tokens,
 * 3) lowest seat index as a tie-breaker so the badge never flickers.
 */
fun computeLeaderSeat(snapshot: GameSnapshot): Int {
    val seatCount = snapshot.seatArms.size
    if (seatCount <= 0) return 0
    var bestSeat = 0
    var bestFinished = snapshot.perSeatFinishedCounts[0]
    var bestSteps = (0 until 4).sumOf { slot -> snapshot.tokenSteps[slot] }
    for (seat in 1 until seatCount) {
        val finished = snapshot.perSeatFinishedCounts[seat]
        val totalSteps = (0 until 4).sumOf { slot -> snapshot.tokenSteps[seat * 4 + slot] }
        if (finished > bestFinished || (finished == bestFinished && totalSteps > bestSteps)) {
            bestSeat = seat
            bestFinished = finished
            bestSteps = totalSteps
        }
    }
    return bestSeat
}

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
    val botRollDelayMs: Long = 140L,
    val botMoveDelayMs: Long = 320L,
    val diceSpinSteps: Int = 6,
) {
    companion object {
        val Normal = AnimationTimings(
            diceRollMs = 440L,
            diceSettleMs = 120L,
            yardExitMs = 200L,
            stepHopMs = 135L,
            hopFrames = 8,
            captureMs = 260L,
            finishCueMs = 220L,
            bonusCueMs = 220L,
            noMoveCueMs = 260L,
            forfeitCueMs = 420L,
            victoryCueMs = 360L,
            autoPlayDelayMs = 240L,
            botRollDelayMs = 140L,
            botMoveDelayMs = 320L,
            diceSpinSteps = 6,
        )

        val Fast = AnimationTimings(
            diceRollMs = 250L,
            diceSettleMs = 70L,
            yardExitMs = 100L,
            stepHopMs = 68L,
            hopFrames = 5,
            captureMs = 130L,
            finishCueMs = 110L,
            bonusCueMs = 110L,
            noMoveCueMs = 130L,
            forfeitCueMs = 210L,
            victoryCueMs = 180L,
            autoPlayDelayMs = 120L,
            botRollDelayMs = 70L,
            botMoveDelayMs = 180L,
            diceSpinSteps = 5,
        )

        /**
         * Reduce-motion timings (`ANIMATOR_DURATION_SCALE == 0`): disables dice tumble and
         * hop arc bounce, shortens step hops, and keeps bot pacing >= 400 ms for readability.
         */
        val ReduceMotion = AnimationTimings(
            diceRollMs = 0L,
            diceSettleMs = 35L,
            yardExitMs = 45L,
            stepHopMs = 30L,
            hopFrames = 1,
            captureMs = 70L,
            finishCueMs = 50L,
            bonusCueMs = 50L,
            noMoveCueMs = 50L,
            forfeitCueMs = 100L,
            victoryCueMs = 100L,
            autoPlayDelayMs = 60L,
            botRollDelayMs = 100L,
            botMoveDelayMs = 400L,
            diceSpinSteps = 0,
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
    val isBotThinking: Boolean = false,
    val activeHop: TokenHopAnimation? = null,
    val captureEffect: CaptureEffectUi? = null,
    val homeFinishEffect: HomeFinishEffectUi? = null,
    val reactions: Map<Int, PlayerReactionUi> = emptyMap(),
    val recentRolls: List<RecentRollUi> = emptyList(),
    val leaderSeat: Int = 0,
    val statusBanner: String = "",
    val disambiguation: TapResolution.Disambiguate? = null,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    val autoPlaySingleMove: Boolean = true,
    val boardTheme: BoardTheme = BoardTheme.ROYAL_COURTYARD,
    val avatarStyle: AvatarStyle = AvatarStyle.MASCOTS,
    val reduceMotion: Boolean = false,
    val isPaused: Boolean = false,
    val showResults: Boolean = false,
    val totalTurns: Int = 1,
    val totalCaptures: Int = 0,
) {
    val isHumanTurn: Boolean
        get() = players.getOrNull(snapshot.currentSeat)?.controller is PlayerController.Human

    val isInputLocked: Boolean
        get() = !isHumanTurn ||
            isPlayingEvents ||
            isAutoPlaying ||
            isBotThinking ||
            isPaused ||
            showResults ||
            snapshot.phase == GamePhase.GameOver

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
    val matchGeneration: Long,
    val turnDelta: Int = events.count { it is GameEvent.TurnPassed },
    val captureDelta: Int = events.count { it is GameEvent.TokenCaptured },
)

private object NoOpGameSaveRepository : GameSaveRepository {
    override val hasValidSave = kotlinx.coroutines.flow.flowOf(false)
    override suspend fun save(state: AppSaveState) = Unit
    override suspend fun load(): SaveLoadResult = SaveLoadResult.Empty
    override suspend fun clear() = Unit
}

/**
 * Owns [LudoEngine] for a local Pass-and-Play or Play-vs-Bots match, runs all engine calls and bot
 * decisions off the main thread, guards `mutate -> persist -> emit` behind a single [Mutex] +
 * [NonCancellable], exposes an immutable [StateFlow]<[GameUiState]>, and replays [GameEvent] lists
 * through a single coroutine event-queue player.
 */
class GameViewModel(
    private val playerConfigs: List<PlayerSetupConfig>,
    private val mode: MatchMode = MatchMode.PASS_AND_PLAY,
    private val rules: RulesConfig = RulesConfig(),
    private val matchId: Long = 0L,
    private val seedFactory: () -> Long = { SecureRandom().nextLong() },
    private val engineDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val normalTimings: AnimationTimings = AnimationTimings.Normal,
    private val fastTimings: AnimationTimings = AnimationTimings.Fast,
    private val reduceMotionTimings: AnimationTimings = AnimationTimings.ReduceMotion,
    private val saveRepository: GameSaveRepository = NoOpGameSaveRepository,
    private val settingsRepository: SettingsRepository = InMemorySettingsRepository(),
    private val soundPlayer: SoundPlayer = NoOpSoundPlayer,
    private val hapticPlayer: HapticFeedbackPlayer = NoOpHapticFeedbackPlayer,
    private val aiWeights: AiWeights = AiWeights.DEFAULT,
    private val reactionRandom: Random = Random.Default,
    initialSave: AppSaveState? = null,
    initialSettings: AppSettings = AppSettings(),
    initialReduceMotion: Boolean = false,
) : ViewModel() {

    private val boardSpec = BoardSpec(4)
    private val seatArms = initialSave?.engineSave?.seatArms
        ?: defaultSeatArms(boardSpec.arms, playerConfigs.size)
    private val players: List<PlayerUiInfo> = playerConfigs.mapIndexed { seat, config ->
        PlayerUiInfo(
            seat = seat,
            arm = seatArms[seat],
            name = config.name.ifBlank { config.color.displayName },
            color = config.color,
            controller = config.controller,
        )
    }

    private val engineMutex = Mutex()
    private var engine: LudoEngine = if (initialSave != null) {
        LudoEngine.restore(initialSave.toEngineSaveState())
    } else {
        createEngine()
    }
    private val botRngStates: Array<Long?> = Array(playerConfigs.size) { seat ->
        val ctrl = playerConfigs[seat].controller
        if (ctrl is PlayerController.Bot) {
            initialSave?.botRngStates?.getOrNull(seat) ?: seedFactory()
        } else {
            null
        }
    }
    private val hardBotsBySeat: Array<HardBot?> = Array(playerConfigs.size) { seat ->
        val ctrl = playerConfigs[seat].controller
        if (ctrl is PlayerController.Bot && ctrl.difficulty.aiTier == AiTier.HARD) {
            HardBot(
                weights = aiWeights,
                maxLeafNodes = HardBot.DEFAULT_MAX_LEAF_NODES,
                timeLimitMs = HardBot.DEFAULT_APP_TIME_LIMIT_MS,
            )
        } else {
            null
        }
    }

    // Authoritative turn/capture counters guarded by engineMutex for persistence.
    private var engineTotalTurns: Int = initialSave?.totalTurns ?: 1
    private var engineTotalCaptures: Int = initialSave?.totalCaptures ?: 0

    @Volatile
    private var stateVersion: Long = 0L

    @Volatile
    private var currentMatchGeneration: Long = 0L

    @Volatile
    private var isPausedFlag: Boolean = false

    @Volatile
    private var isInForeground: Boolean = true

    private val playbackChannel = Channel<PlaybackBatch>(Channel.UNLIMITED)
    private var activePlaybackJob: Job? = null
    private var autoPlayJob: Job? = null
    private var botTurnJob: Job? = null
    private var homeFinishJob: Job? = null
    private val reactionJobs = HashMap<Int, Job>()
    private var reactionIdCounter: Long = 0L
    private var rollIdCounter: Long = 0L
    private var effectIdCounter: Long = 0L
    private var engineActionInFlight: Boolean = false
    private var latestSnapshot: GameSnapshot = engine.snapshot()
    private var pendingTurnDelta: Int = 0
    private var pendingCaptureDelta: Int = 0

    private val _uiState = MutableStateFlow(
        initialUiState(
            snapshot = latestSnapshot,
            settings = initialSettings,
            reduceMotion = initialReduceMotion,
            totalTurns = engineTotalTurns,
            totalCaptures = engineTotalCaptures,
        ),
    )
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    init {
        soundPlayer.setMuted(!initialSettings.soundEnabled)
        startEventQueuePlayer()
        observeSettings()
        viewModelScope.launch {
            scheduleNextAutomation()
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                val wasAutoPlay = _uiState.value.autoPlaySingleMove
                soundPlayer.setMuted(!settings.soundEnabled)
                _uiState.update {
                    it.copy(
                        soundEnabled = settings.soundEnabled,
                        hapticsEnabled = settings.hapticsEnabled,
                        animationSpeed = settings.animationSpeed,
                        autoPlaySingleMove = settings.autoPlaySingleMove,
                        boardTheme = settings.boardTheme,
                        avatarStyle = settings.avatarStyle,
                    )
                }
                if (settings.autoPlaySingleMove && !wasAutoPlay) {
                    scheduleNextAutomation()
                } else if (!settings.autoPlaySingleMove && wasAutoPlay) {
                    autoPlayJob?.cancel()
                    autoPlayJob = null
                    _uiState.update { it.copy(isAutoPlaying = false) }
                }
            }
        }
    }

    private fun createEngine(): LudoEngine =
        LudoEngine(
            board = boardSpec,
            seatArms = seatArms,
            rules = rules,
            dice = SplitMix64Dice(seedFactory()),
        )

    private fun initialUiState(
        snapshot: GameSnapshot,
        settings: AppSettings,
        reduceMotion: Boolean,
        totalTurns: Int = 1,
        totalCaptures: Int = 0,
    ): GameUiState =
        GameUiState(
            players = players,
            snapshot = snapshot,
            displayedTokenSteps = snapshot.tokenSteps,
            displayedCurrentSeat = snapshot.currentSeat,
            displayedFinishedSeats = snapshot.finishedSeats,
            diceValue = snapshot.pendingRoll,
            leaderSeat = computeLeaderSeat(snapshot),
            statusBanner = settledBanner(snapshot),
            soundEnabled = settings.soundEnabled,
            hapticsEnabled = settings.hapticsEnabled,
            animationSpeed = settings.animationSpeed,
            autoPlaySingleMove = settings.autoPlaySingleMove,
            boardTheme = settings.boardTheme,
            avatarStyle = settings.avatarStyle,
            reduceMotion = reduceMotion,
            totalTurns = totalTurns,
            totalCaptures = totalCaptures,
        )

    private fun startEventQueuePlayer() {
        viewModelScope.launch {
            for (batch in playbackChannel) {
                if (batch.matchGeneration != currentMatchGeneration) continue
                latestSnapshot = batch.targetSnapshot
                pendingTurnDelta = batch.turnDelta
                pendingCaptureDelta = batch.captureDelta
                if (!isInForeground) {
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
                if (batch.matchGeneration == currentMatchGeneration) {
                    scheduleNextAutomation()
                }
            }
        }
    }

    fun rollDice() {
        val current = _uiState.value
        if (!current.canRoll || engineActionInFlight) return
        val capturedVersion = stateVersion
        val capturedGeneration = currentMatchGeneration
        engineActionInFlight = true
        autoPlayJob?.cancel()
        autoPlayJob = null

        _uiState.update { it.copy(disambiguation = null, isPlayingEvents = true) }

        viewModelScope.launch {
            var committed = false
            try {
                withContext(engineDispatcher) {
                    engineMutex.withLock {
                        if (isPausedFlag ||
                            stateVersion != capturedVersion ||
                            currentMatchGeneration != capturedGeneration ||
                            engine.phase != GamePhase.AwaitingRoll ||
                            !isHumanSeat(engine.currentSeat)
                        ) {
                            return@withLock
                        }
                        withContext(NonCancellable) {
                            val events = engine.roll()
                            commitMutationLocked(events, capturedGeneration)
                            committed = true
                        }
                    }
                }
            } finally {
                engineActionInFlight = false
                if (!committed) {
                    _uiState.update { it.copy(isPlayingEvents = false) }
                }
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
            reduceMotion = current.reduceMotion,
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
        if (!current.isHumanTurn || current.isPaused || current.showResults || current.isPlayingEvents || engineActionInFlight) {
            return
        }
        if (current.snapshot.phase != GamePhase.AwaitingMove) return

        val capturedVersion = stateVersion
        val capturedGeneration = currentMatchGeneration
        engineActionInFlight = true
        autoPlayJob?.cancel()
        autoPlayJob = null
        _uiState.update { it.copy(disambiguation = null, isAutoPlaying = false, isPlayingEvents = true) }

        viewModelScope.launch {
            var committed = false
            try {
                withContext(engineDispatcher) {
                    engineMutex.withLock {
                        if (isPausedFlag ||
                            stateVersion != capturedVersion ||
                            currentMatchGeneration != capturedGeneration ||
                            engine.phase != GamePhase.AwaitingMove ||
                            !isHumanSeat(engine.currentSeat)
                        ) {
                            return@withLock
                        }
                        withContext(NonCancellable) {
                            val events = engine.play(move)
                            commitMutationLocked(events, capturedGeneration)
                            committed = true
                        }
                    }
                }
            } finally {
                engineActionInFlight = false
                if (!committed) {
                    _uiState.update { it.copy(isPlayingEvents = false) }
                }
            }
        }
    }

    fun setPaused(paused: Boolean) {
        isPausedFlag = paused
        if (paused) {
            stateVersion++
            autoPlayJob?.cancel()
            autoPlayJob = null
            botTurnJob?.cancel()
            botTurnJob = null
            _uiState.update {
                it.copy(
                    isPaused = true,
                    isAutoPlaying = false,
                    isBotThinking = false,
                    disambiguation = null,
                )
            }
        } else {
            _uiState.update { it.copy(isPaused = false) }
            scheduleNextAutomation()
        }
    }

    fun setAnimationSpeed(speed: AnimationSpeed) {
        _uiState.update { it.copy(animationSpeed = speed) }
        viewModelScope.launch {
            settingsRepository.setAnimationSpeed(speed)
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundPlayer.setMuted(!enabled)
        _uiState.update { it.copy(soundEnabled = enabled) }
        viewModelScope.launch {
            settingsRepository.setSoundEnabled(enabled)
        }
    }

    fun setAutoPlaySingleMove(enabled: Boolean) {
        _uiState.update { it.copy(autoPlaySingleMove = enabled) }
        viewModelScope.launch {
            settingsRepository.setAutoPlaySingleMove(enabled)
        }
        if (enabled) {
            scheduleNextAutomation()
        } else {
            autoPlayJob?.cancel()
            autoPlayJob = null
            _uiState.update { it.copy(isAutoPlaying = false) }
        }
    }

    fun setBoardTheme(theme: BoardTheme) {
        _uiState.update { it.copy(boardTheme = theme) }
        viewModelScope.launch {
            settingsRepository.setBoardTheme(theme)
        }
    }

    fun setReduceMotion(reduceMotion: Boolean) {
        _uiState.update { it.copy(reduceMotion = reduceMotion) }
    }

    fun restartMatch() {
        autoPlayJob?.cancel()
        autoPlayJob = null
        botTurnJob?.cancel()
        botTurnJob = null
        activePlaybackJob?.cancel()
        activePlaybackJob = null
        clearAllReactions()
        isPausedFlag = false
        currentMatchGeneration++
        stateVersion++

        viewModelScope.launch {
            val freshSnapshot = withContext(engineDispatcher) {
                engineMutex.withLock {
                    withContext(NonCancellable) {
                        stateVersion++
                        engine = createEngine()
                        for (seat in playerConfigs.indices) {
                            botRngStates[seat] = if (playerConfigs[seat].controller is PlayerController.Bot) {
                                seedFactory()
                            } else {
                                null
                            }
                            hardBotsBySeat[seat]?.resetStats()
                        }
                        engineTotalTurns = 1
                        engineTotalCaptures = 0
                        saveRepository.clear()
                        engine.snapshot()
                    }
                }
            }
            latestSnapshot = freshSnapshot
            pendingTurnDelta = 0
            pendingCaptureDelta = 0
            val prev = _uiState.value
            _uiState.value = initialUiState(
                snapshot = freshSnapshot,
                settings = AppSettings(
                    soundEnabled = prev.soundEnabled,
                    hapticsEnabled = prev.hapticsEnabled,
                    animationSpeed = prev.animationSpeed,
                    autoPlaySingleMove = prev.autoPlaySingleMove,
                    boardTheme = prev.boardTheme,
                    avatarStyle = prev.avatarStyle,
                ),
                reduceMotion = prev.reduceMotion,
            )
            scheduleNextAutomation()
        }
    }

    fun onAppBackgrounded() {
        isInForeground = false
        stateVersion++
        autoPlayJob?.cancel()
        autoPlayJob = null
        botTurnJob?.cancel()
        botTurnJob = null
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
        scheduleNextAutomation()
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
                controller = player.controller,
            )
        }
        return MatchResultsNav(
            players = playerConfigs,
            standings = standings,
            totalTurns = _uiState.value.totalTurns,
            totalCaptures = _uiState.value.totalCaptures,
            mode = mode,
        )
    }

    override fun onCleared() {
        autoPlayJob?.cancel()
        botTurnJob?.cancel()
        clearAllReactions()
        soundPlayer.release()
        super.onCleared()
    }

    private fun triggerReaction(seat: Int, reaction: PlayerReaction) {
        reactionJobs.remove(seat)?.cancel()
        val id = ++reactionIdCounter
        val options = reaction.emojis
        val chosenEmoji = options[reactionRandom.nextInt(options.size)]
        val badge = PlayerReactionUi(seat = seat, reaction = reaction, emoji = chosenEmoji, id = id)
        _uiState.update { state ->
            state.copy(reactions = state.reactions + (seat to badge))
        }
        val durationMs = when {
            _uiState.value.reduceMotion -> 900L
            _uiState.value.animationSpeed == AnimationSpeed.FAST -> 1050L
            else -> 1600L
        }
        reactionJobs[seat] = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { state ->
                if (state.reactions[seat]?.id == id) {
                    state.copy(reactions = state.reactions - seat)
                } else {
                    state
                }
            }
        }
    }

    private fun clearAllReactions() {
        reactionJobs.values.forEach { it.cancel() }
        reactionJobs.clear()
        homeFinishJob?.cancel()
        homeFinishJob = null
    }

    private fun triggerHomeFinishEffect(arm: Int) {
        homeFinishJob?.cancel()
        val id = ++effectIdCounter
        _uiState.update { it.copy(homeFinishEffect = HomeFinishEffectUi(arm = arm, id = id)) }
        val durationMs = if (_uiState.value.reduceMotion) 180L else 520L
        homeFinishJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { state ->
                if (state.homeFinishEffect?.id == id) {
                    state.copy(homeFinishEffect = null)
                } else {
                    state
                }
            }
        }
    }

    /**
     * Must be called inside `engineMutex.withLock` and `withContext(NonCancellable)`.
     * Updates counters, awaits durable persistence via [saveRepository] (clearing on
     * [GamePhase.GameOver]), and emits the [PlaybackBatch] to [playbackChannel].
     */
    private suspend fun commitMutationLocked(
        events: List<GameEvent>,
        expectedGeneration: Long,
    ): GameSnapshot {
        val snap = engine.snapshot()
        if (expectedGeneration != currentMatchGeneration) {
            return snap
        }
        stateVersion++
        engineTotalTurns += events.count { it is GameEvent.TurnPassed }
        engineTotalCaptures += events.count { it is GameEvent.TokenCaptured }

        if (snap.phase == GamePhase.GameOver) {
            saveRepository.clear()
        } else {
            saveRepository.save(
                AppSaveState.fromEngine(
                    matchId = matchId,
                    engineSave = engine.save(),
                    mode = mode,
                    players = playerConfigs,
                    botRngStates = botRngStates.toList(),
                    totalTurns = engineTotalTurns,
                    totalCaptures = engineTotalCaptures,
                ),
            )
        }

        playbackChannel.trySend(
            PlaybackBatch(
                events = events,
                targetSnapshot = snap,
                matchGeneration = expectedGeneration,
            ),
        )
        return snap
    }

    private fun isHumanSeat(seat: Int): Boolean =
        players.getOrNull(seat)?.controller is PlayerController.Human

    private fun currentTimings(): AnimationTimings {
        val state = _uiState.value
        if (state.reduceMotion) return reduceMotionTimings
        return when (state.animationSpeed) {
            AnimationSpeed.NORMAL -> normalTimings
            AnimationSpeed.FAST -> fastTimings
        }
    }

    private fun playSoundIfEnabled(effect: SoundEffect) {
        if (_uiState.value.soundEnabled) {
            soundPlayer.play(effect)
        }
    }

    private fun playDiceHapticIfEnabled() {
        if (_uiState.value.hapticsEnabled) {
            hapticPlayer.onDiceResult()
        }
    }

    private fun playCaptureHapticIfEnabled() {
        if (_uiState.value.hapticsEnabled) {
            hapticPlayer.onCapture()
        }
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

        var batchHighlightBanner: String? = null
        try {
            for (event in batch.events) {
                val timings = currentTimings()
                when (event) {
                    is GameEvent.DiceRolled -> {
                        playSoundIfEnabled(SoundEffect.DICE_RATTLE)
                        val spinSteps = timings.diceSpinSteps
                        if (!_uiState.value.reduceMotion && timings.diceRollMs > 0L && spinSteps > 0) {
                            val stepDelay = (timings.diceRollMs / spinSteps).coerceAtLeast(0L)
                            for (frame in 0 until spinSteps) {
                                val previewFace = ((event.value + (frame % 5)) % 6) + 1
                                _uiState.update {
                                    it.copy(
                                        isRollingDice = true,
                                        diceValue = previewFace,
                                        statusBanner = "${players[event.seat].name} rolling...",
                                    )
                                }
                                if (stepDelay > 0L) delay(stepDelay)
                            }
                        }
                        val rollEntry = RecentRollUi(
                            seat = event.seat,
                            value = event.value,
                            id = ++rollIdCounter,
                        )
                        val rolledText = if (event.value == 6) {
                            triggerReaction(event.seat, PlayerReaction.ROLLED_SIX)
                            playSoundIfEnabled(SoundEffect.DICE_SIX)
                            if (players[event.seat].name.equals("You", ignoreCase = true)) {
                                "Rolled a 6 — Bonus Roll!"
                            } else {
                                "${players[event.seat].name} rolled 6 — Bonus Roll!"
                            }
                        } else {
                            "${players[event.seat].name} rolled ${event.value}"
                        }
                        _uiState.update {
                            it.copy(
                                isRollingDice = false,
                                diceValue = event.value,
                                recentRolls = (it.recentRolls + rollEntry).takeLast(3),
                                statusBanner = rolledText,
                            )
                        }
                        playDiceHapticIfEnabled()
                        if (timings.diceSettleMs > 0L) delay(timings.diceSettleMs)
                    }

                    is GameEvent.TokenLeftYard -> {
                        val seat = event.token / 4
                        _uiState.update {
                            it.copy(statusBanner = "${players[seat].name} deployed a token")
                        }
                        playSoundIfEnabled(SoundEffect.TOKEN_HOP)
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
                            playSoundIfEnabled(SoundEffect.TOKEN_HOP)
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
                        triggerReaction(victimSeat, PlayerReaction.CAPTURED_VICTIM)
                        triggerReaction(attackerSeat, PlayerReaction.CAPTURED_ATTACKER)
                        val captureBanner = if (players[attackerSeat].name.equals("You", ignoreCase = true)) {
                            "Captured ${players[victimSeat].name}!"
                        } else {
                            "${players[attackerSeat].name} captured ${players[victimSeat].name}!"
                        }
                        batchHighlightBanner = captureBanner
                        _uiState.update {
                            it.copy(
                                displayedTokenSteps = workingSteps.toList(),
                                captureEffect = CaptureEffectUi(
                                    absSquare = event.absSquare,
                                    victimSeat = victimSeat,
                                    id = ++effectIdCounter,
                                ),
                                totalCaptures = it.totalCaptures + 1,
                                statusBanner = captureBanner,
                            )
                        }
                        playSoundIfEnabled(SoundEffect.CAPTURE)
                        playCaptureHapticIfEnabled()
                        val burstMs = timings.captureMs.coerceAtLeast(if (_uiState.value.reduceMotion) timings.captureMs else 320L)
                        if (burstMs > 0L) delay(burstMs)
                        _uiState.update { it.copy(captureEffect = null) }
                    }

                    is GameEvent.TokenFinished -> {
                        val seat = event.token / 4
                        triggerReaction(seat, PlayerReaction.PAWN_HOME)
                        triggerHomeFinishEffect(seatArms[seat])
                        val homeBanner = if (players[seat].name.equals("You", ignoreCase = true)) {
                            "Reached Home!"
                        } else {
                            "${players[seat].name} reached Home!"
                        }
                        batchHighlightBanner = homeBanner
                        _uiState.update {
                            it.copy(statusBanner = homeBanner)
                        }
                        playSoundIfEnabled(SoundEffect.PAWN_HOME)
                        if (timings.finishCueMs > 0L) delay(timings.finishCueMs)
                    }

                    is GameEvent.BonusRoll -> {
                        val bonusBanner = when (event.reason) {
                            BonusReason.SIX -> if (players[event.seat].name.equals("You", ignoreCase = true)) {
                                "Rolled a 6 — Bonus Roll!"
                            } else {
                                "${players[event.seat].name} rolled 6 — Bonus Roll!"
                            }
                            BonusReason.CAPTURE -> batchHighlightBanner ?: "${players[event.seat].name}: Bonus Roll!"
                            BonusReason.FINISH -> batchHighlightBanner ?: "Reached Home — Bonus Roll!"
                        }
                        batchHighlightBanner = bonusBanner
                        _uiState.update {
                            it.copy(statusBanner = bonusBanner)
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
                        batchHighlightBanner = null
                        _uiState.update {
                            it.copy(
                                displayedCurrentSeat = currentSeat,
                                totalTurns = it.totalTurns + 1,
                                statusBanner = "${possessiveTurnLabel(players[currentSeat].name)} — Roll the dice",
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
                                statusBanner = winBannerLabel(players[event.winnerSeat].name),
                            )
                        }
                        playSoundIfEnabled(SoundEffect.VICTORY)
                        if (timings.victoryCueMs > 0L) delay(timings.victoryCueMs)
                    }
                }
            }

            pendingTurnDelta = 0
            pendingCaptureDelta = 0
            val newLeader = computeLeaderSeat(batch.targetSnapshot)
            _uiState.update {
                it.copy(
                    snapshot = batch.targetSnapshot,
                    displayedTokenSteps = batch.targetSnapshot.tokenSteps,
                    displayedCurrentSeat = batch.targetSnapshot.currentSeat,
                    displayedFinishedSeats = batch.targetSnapshot.finishedSeats,
                    leaderSeat = newLeader,
                    isRollingDice = false,
                    isPlayingEvents = false,
                    activeHop = null,
                    captureEffect = null,
                    showResults = batch.targetSnapshot.phase == GamePhase.GameOver,
                    statusBanner = settledBanner(batch.targetSnapshot, batchHighlightBanner),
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
            if (durationMs > 0L) delay(durationMs)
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
            current.isBotThinking ||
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
                leaderSeat = computeLeaderSeat(snap),
                diceValue = snap.pendingRoll ?: it.diceValue,
                isRollingDice = false,
                isPlayingEvents = false,
                isAutoPlaying = false,
                isBotThinking = false,
                activeHop = null,
                captureEffect = null,
                homeFinishEffect = null,
                reactions = emptyMap(),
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
                leaderSeat = computeLeaderSeat(snapshot),
                diceValue = snapshot.pendingRoll ?: lastDice ?: it.diceValue,
                isRollingDice = false,
                isPlayingEvents = false,
                isAutoPlaying = false,
                isBotThinking = false,
                activeHop = null,
                captureEffect = null,
                homeFinishEffect = null,
                reactions = emptyMap(),
                disambiguation = null,
                showResults = snapshot.phase == GamePhase.GameOver,
                totalTurns = it.totalTurns + turnDelta,
                totalCaptures = it.totalCaptures + captureDelta,
                statusBanner = settledBanner(snapshot),
            )
        }
    }

    private fun scheduleNextAutomation() {
        val current = _uiState.value
        if (!isInForeground) return
        if (current.isPaused || current.isPlayingEvents || current.showResults || engineActionInFlight) return
        val snap = current.snapshot
        if (snap.phase == GamePhase.GameOver) return

        val seat = snap.currentSeat
        val controller = players.getOrNull(seat)?.controller ?: return
        when (controller) {
            is PlayerController.Bot -> scheduleBotTurn(snap, seat, controller)
            PlayerController.Human -> scheduleHumanAutoPlay(current, snap)
        }
    }

    private fun scheduleHumanAutoPlay(current: GameUiState, snap: GameSnapshot) {
        if (!current.autoPlaySingleMove) return
        if (snap.phase != GamePhase.AwaitingMove || snap.legalMoves.isEmpty()) return
        if (autoPlayJob?.isActive == true) return

        val sharedSteps = snap.tokenSteps[snap.legalMoves[0].token]
        if (!snap.legalMoves.all { snap.tokenSteps[it.token] == sharedSteps }) return

        val chosenMove = snap.legalMoves.minBy { it.token }
        val delayMs = currentTimings().autoPlayDelayMs

        autoPlayJob = viewModelScope.launch {
            _uiState.update { it.copy(isAutoPlaying = true) }
            if (delayMs > 0L) delay(delayMs)
            val latest = _uiState.value
            val latestMoves = latest.snapshot.legalMoves
            val stillSameSteps = latestMoves.isNotEmpty() &&
                latestMoves.all { latest.snapshot.tokenSteps[it.token] == sharedSteps } &&
                latestMoves.minByOrNull { it.token } == chosenMove
            if (isInForeground &&
                !latest.isPaused &&
                latest.autoPlaySingleMove &&
                latest.isHumanTurn &&
                latest.snapshot.phase == GamePhase.AwaitingMove &&
                stillSameSteps
            ) {
                _uiState.update { it.copy(isAutoPlaying = false) }
                playMove(chosenMove)
            } else {
                _uiState.update { it.copy(isAutoPlaying = false) }
            }
        }
    }

    private fun scheduleBotTurn(
        snap: GameSnapshot,
        seat: Int,
        controller: PlayerController.Bot,
    ) {
        if (botTurnJob?.isActive == true) return
        val capturedVersion = stateVersion
        val capturedGeneration = currentMatchGeneration
        val timings = currentTimings()

        botTurnJob = viewModelScope.launch {
            var emittedBatch = false
            try {
                when (snap.phase) {
                    GamePhase.AwaitingRoll -> {
                        val rollDelayMs = timings.botRollDelayMs
                        if (rollDelayMs > 0L) delay(rollDelayMs)
                        ensureActive()

                        _uiState.update { it.copy(isPlayingEvents = true, disambiguation = null) }
                        withContext(engineDispatcher) {
                            engineMutex.withLock {
                                if (stateVersion != capturedVersion ||
                                    currentMatchGeneration != capturedGeneration ||
                                    isPausedFlag ||
                                    !isInForeground ||
                                    engine.phase != GamePhase.AwaitingRoll ||
                                    engine.currentSeat != seat
                                ) {
                                    return@withLock
                                }
                                withContext(NonCancellable) {
                                    val events = engine.roll()
                                    commitMutationLocked(events, capturedGeneration)
                                    emittedBatch = true
                                }
                            }
                        }
                    }

                    GamePhase.AwaitingMove -> {
                        val pendingRoll = snap.pendingRoll ?: return@launch
                        _uiState.update { it.copy(isBotThinking = true) }

                        val initialRngState = withContext(engineDispatcher) {
                            engineMutex.withLock {
                                if (stateVersion != capturedVersion ||
                                    currentMatchGeneration != capturedGeneration ||
                                    isPausedFlag ||
                                    !isInForeground ||
                                    engine.phase != GamePhase.AwaitingMove ||
                                    engine.currentSeat != seat
                                ) {
                                    null
                                } else {
                                    botRngStates[seat] ?: 0L
                                }
                            }
                        } ?: return@launch

                        val tempRng = BotRng(initialRngState)
                        val bot: Bot = when (controller.difficulty.aiTier) {
                            AiTier.HARD -> hardBotsBySeat[seat] ?: createBot(
                                tier = AiTier.HARD,
                                rng = tempRng,
                                weights = aiWeights,
                                timeLimitMs = HardBot.DEFAULT_APP_TIME_LIMIT_MS,
                            )
                            AiTier.EASY -> SoftmaxBot(
                                includeSafetyAndRisk = false,
                                temperature = aiWeights.easyTemperature,
                                rng = tempRng,
                                weights = aiWeights,
                            )
                            AiTier.MEDIUM -> SoftmaxBot(
                                includeSafetyAndRisk = true,
                                temperature = aiWeights.mediumTemperature,
                                rng = tempRng,
                                weights = aiWeights,
                            )
                        }

                        val searchStartMark = TimeSource.Monotonic.markNow()
                        val chosenMove = withContext(engineDispatcher) {
                            bot.chooseMove(snap, pendingRoll, snap.legalMoves)
                        }
                        val elapsedMs = searchStartMark.elapsedNow().inWholeMilliseconds
                        ensureActive()

                        val targetDelayMs = timings.botMoveDelayMs
                        val remainingDelayMs = max(0L, targetDelayMs - elapsedMs)
                        if (remainingDelayMs > 0L) delay(remainingDelayMs)
                        ensureActive()

                        _uiState.update { it.copy(isBotThinking = false, isPlayingEvents = true, disambiguation = null) }
                        withContext(engineDispatcher) {
                            engineMutex.withLock {
                                if (stateVersion != capturedVersion ||
                                    currentMatchGeneration != capturedGeneration ||
                                    isPausedFlag ||
                                    !isInForeground ||
                                    engine.phase != GamePhase.AwaitingMove ||
                                    engine.currentSeat != seat
                                ) {
                                    return@withLock
                                }
                                withContext(NonCancellable) {
                                    botRngStates[seat] = tempRng.state
                                    val events = engine.play(chosenMove)
                                    commitMutationLocked(events, capturedGeneration)
                                    emittedBatch = true
                                }
                            }
                        }
                    }

                    GamePhase.GameOver -> Unit
                }
            } finally {
                if (botTurnJob === coroutineContext[Job]) {
                    botTurnJob = null
                }
                _uiState.update { state ->
                    state.copy(
                        isBotThinking = false,
                        isPlayingEvents = if (emittedBatch) state.isPlayingEvents else false,
                    )
                }
                scheduleNextAutomation()
            }
        }
    }

    private fun settledBanner(
        snapshot: GameSnapshot,
        highlightPrefix: String? = null,
    ): String =
        when (snapshot.phase) {
            GamePhase.AwaitingRoll -> {
                val player = players[snapshot.currentSeat]
                val turnPrompt = possessiveTurnLabel(player.name)
                if (player.controller is PlayerController.Bot) {
                    if (highlightPrefix != null) highlightPrefix else "$turnPrompt..."
                } else {
                    if (highlightPrefix != null) highlightPrefix else "$turnPrompt — Roll the dice"
                }
            }
            GamePhase.AwaitingMove -> {
                val player = players[snapshot.currentSeat]
                if (player.controller is PlayerController.Bot) {
                    "${player.name} rolled ${snapshot.pendingRoll}"
                } else {
                    "${player.name} rolled ${snapshot.pendingRoll} — Choose a token"
                }
            }
            GamePhase.GameOver -> {
                val winner = snapshot.finishedSeats.firstOrNull() ?: snapshot.currentSeat
                winBannerLabel(players[winner].name)
            }
        }

    private fun extractLastDice(events: List<GameEvent>): Int? =
        events.filterIsInstance<GameEvent.DiceRolled>().lastOrNull()?.value
}
