package ludo.app.ui.game

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ludo.app.model.AnimationSpeed
import ludo.app.model.BoardTheme
import ludo.app.model.MatchResultsNav
import ludo.app.model.PlayerUiInfo
import ludo.app.model.possessiveTurnLabel
import ludo.app.ui.board.BoardThemePalette
import ludo.app.ui.board.DiceControlButton
import ludo.app.ui.board.LudoBoard
import ludo.app.ui.board.PhysicalDiceFaceCanvas
import ludo.app.ui.board.PlayerHudChip
import ludo.app.ui.board.TokenMarkerSwatch
import ludo.app.ui.board.canUseInYardHud
import ludo.app.ui.board.createBoardGeometry
import ludo.app.ui.components.CrownIcon
import ludo.app.ui.components.Game3DIconButton
import ludo.app.ui.components.PauseBarsIcon
import ludo.app.ui.components.SoundSpeakerIcon
import ludo.app.ui.components.ThemedAppBackdrop
import ludo.engine.GamePhase

@Composable
fun GameScreen(
    viewModel: GameViewModel,
    onQuitToHome: () -> Unit,
    onMatchCompleted: (MatchResultsNav) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val themePalette = remember(uiState.boardTheme) { BoardThemePalette.forTheme(uiState.boardTheme) }

    fun readReduceMotion(): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        return scale == 0f
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.setReduceMotion(readReduceMotion())
        viewModel.onAppForegrounded()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppBackgrounded()
    }

    LaunchedEffect(uiState.showResults) {
        if (uiState.showResults) {
            onMatchCompleted(viewModel.buildMatchResults())
        }
    }

    BackHandler(enabled = !uiState.isPaused && !uiState.showResults) {
        viewModel.setPaused(true)
    }

    val leaderPlayer = uiState.players.getOrNull(uiState.leaderSeat) ?: uiState.players.first()

    ThemedAppBackdrop(palette = themePalette, modifier = modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                val density = LocalDensity.current
                val isLandscape = maxWidth > maxHeight
                val arms = uiState.snapshot.board.arms

                if (isLandscape) {
                    val maxBoardSquare = minOf(maxHeight, (maxWidth - 224.dp).coerceAtLeast(200.dp))
                    val candidateSizePx = with(density) { maxBoardSquare.toPx() }.coerceAtLeast(120f)
                    val probeGeom = remember(arms, candidateSizePx) { createBoardGeometry(arms, candidateSizePx) }
                    val useInYard = canUseInYardHud(probeGeom, density.density)

                    val sidePanelReserve = if (useInYard) {
                        (maxWidth * 0.30f).coerceIn(220.dp, 310.dp)
                    } else {
                        (maxWidth * 0.42f).coerceIn(260.dp, 380.dp)
                    }
                    val boardMaxSide = minOf(maxHeight - 8.dp, (maxWidth - sidePanelReserve - 14.dp).coerceAtLeast(220.dp))
                    val boardSizePx = with(density) { boardMaxSide.toPx() }.coerceAtLeast(120f)
                    val finalGeom = remember(arms, boardSizePx) { createBoardGeometry(arms, boardSizePx) }
                    val finalUseInYard = canUseInYardHud(finalGeom, density.density)

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LudoBoard(
                                uiState = uiState,
                                boardSizePx = boardSizePx,
                                useInYardHud = finalUseInYard,
                                onRoll = viewModel::rollDice,
                                onBoardTap = viewModel::onBoardTap,
                                onSelectDisambiguatedMove = viewModel::playMove,
                                onDismissDisambiguation = viewModel::dismissDisambiguation,
                            )
                        }

                        Column(
                            modifier = Modifier
                                .widthIn(min = 216.dp, max = sidePanelReserve)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            TopGameHeaderRow(
                                leaderPlayer = leaderPlayer,
                                soundEnabled = uiState.soundEnabled,
                                palette = themePalette,
                                reduceMotion = uiState.reduceMotion,
                                onPause = { viewModel.setPaused(true) },
                                onToggleSound = { viewModel.setSoundEnabled(!uiState.soundEnabled) },
                            )
                            StatusBannerCard(
                                uiState = uiState,
                                palette = themePalette,
                            )
                            if (!finalUseInYard) {
                                PlayerHudStrip(uiState = uiState, twoColumnGrid = true)
                                ActiveDicePanel(
                                    uiState = uiState,
                                    palette = themePalette,
                                    onRoll = viewModel::rollDice,
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f, fill = false))
                            BottomGameControlsBar(
                                uiState = uiState,
                                palette = themePalette,
                                onToggleSpeed = {
                                    val next = if (uiState.animationSpeed == AnimationSpeed.NORMAL) {
                                        AnimationSpeed.FAST
                                    } else {
                                        AnimationSpeed.NORMAL
                                    }
                                    viewModel.setAnimationSpeed(next)
                                },
                                onToggleSound = { viewModel.setSoundEnabled(!uiState.soundEnabled) },
                            )
                        }
                    }
                } else {
                    // Portrait: reserve space for compact Top Zone (~104 dp) + Bottom Zone (~58 dp)
                    val standardReservedVertical = 172.dp
                    val wideBoardMaxSide = minOf(maxWidth - 6.dp, (maxHeight - standardReservedVertical).coerceAtLeast(220.dp))
                    val wideBoardSizePx = with(density) { wideBoardMaxSide.toPx() }.coerceAtLeast(120f)
                    val probeGeom = remember(arms, wideBoardSizePx) { createBoardGeometry(arms, wideBoardSizePx) }
                    val useInYard = canUseInYardHud(probeGeom, density.density)

                    val boardMaxSide = if (useInYard) {
                        wideBoardMaxSide
                    } else {
                        val fallbackReservedVertical = 278.dp
                        minOf(maxWidth - 6.dp, (maxHeight - fallbackReservedVertical).coerceAtLeast(220.dp))
                    }
                    val boardSizePx = with(density) { boardMaxSide.toPx() }.coerceAtLeast(120f)

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TopGameHeaderRow(
                                leaderPlayer = leaderPlayer,
                                soundEnabled = uiState.soundEnabled,
                                palette = themePalette,
                                reduceMotion = uiState.reduceMotion,
                                onPause = { viewModel.setPaused(true) },
                                onToggleSound = { viewModel.setSoundEnabled(!uiState.soundEnabled) },
                            )
                            if (!useInYard) {
                                PlayerHudStrip(uiState = uiState, twoColumnGrid = false)
                            }
                            StatusBannerCard(
                                uiState = uiState,
                                palette = themePalette,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f, fill = true)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LudoBoard(
                                uiState = uiState,
                                boardSizePx = boardSizePx,
                                useInYardHud = useInYard,
                                onRoll = viewModel::rollDice,
                                onBoardTap = viewModel::onBoardTap,
                                onSelectDisambiguatedMove = viewModel::playMove,
                                onDismissDisambiguation = viewModel::dismissDisambiguation,
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (!useInYard) {
                                ActiveDicePanel(
                                    uiState = uiState,
                                    palette = themePalette,
                                    onRoll = viewModel::rollDice,
                                )
                            }
                            BottomGameControlsBar(
                                uiState = uiState,
                                palette = themePalette,
                                onToggleSpeed = {
                                    val next = if (uiState.animationSpeed == AnimationSpeed.NORMAL) {
                                        AnimationSpeed.FAST
                                    } else {
                                        AnimationSpeed.NORMAL
                                    }
                                    viewModel.setAnimationSpeed(next)
                                },
                                onToggleSound = { viewModel.setSoundEnabled(!uiState.soundEnabled) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.isPaused) {
        PauseDialog(
            animationSpeed = uiState.animationSpeed,
            autoPlaySingleMove = uiState.autoPlaySingleMove,
            boardTheme = uiState.boardTheme,
            onResume = { viewModel.setPaused(false) },
            onSelectSpeed = viewModel::setAnimationSpeed,
            onToggleAutoPlay = viewModel::setAutoPlaySingleMove,
            onSelectTheme = viewModel::setBoardTheme,
            onRestart = viewModel::restartMatch,
            onQuitToHome = onQuitToHome,
        )
    }
}

@Composable
private fun TopGameHeaderRow(
    leaderPlayer: PlayerUiInfo,
    soundEnabled: Boolean,
    palette: BoardThemePalette,
    reduceMotion: Boolean,
    onPause: () -> Unit,
    onToggleSound: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Game3DIconButton(
            onClick = onPause,
            containerColor = palette.hudSurfaceColor,
            contentColor = palette.hudPrimaryText,
            lipColor = palette.hudSurfaceLipColor,
            borderColor = palette.hudSurfaceBorderColor,
            reduceMotion = reduceMotion,
            modifier = Modifier.semantics { contentDescription = "Pause" },
        ) {
            PauseBarsIcon(tint = palette.hudPrimaryText, size = 20.dp)
        }

        // Deterministic Leader Pill
        Surface(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 44.dp),
            shape = RoundedCornerShape(14.dp),
            color = palette.hudSurfaceColor,
            border = BorderStroke(1.4.dp, leaderPlayer.color.fillColor.copy(alpha = 0.78f)),
            shadowElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CrownIcon(color = Color(0xFFFBBF24), size = 18.dp)
                Spacer(modifier = Modifier.size(6.dp))
                TokenMarkerSwatch(color = leaderPlayer.color, sizeDp = 16)
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "Lead: ${leaderPlayer.name}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.hudPrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Game3DIconButton(
            onClick = onToggleSound,
            containerColor = palette.hudSurfaceColor,
            contentColor = palette.hudPrimaryText,
            lipColor = palette.hudSurfaceLipColor,
            borderColor = palette.hudSurfaceBorderColor,
            reduceMotion = reduceMotion,
            modifier = Modifier.semantics {
                contentDescription = if (soundEnabled) "Mute sound" else "Unmute sound"
            },
        ) {
            SoundSpeakerIcon(muted = !soundEnabled, tint = palette.hudPrimaryText, size = 20.dp)
        }
    }
}

@Composable
private fun StatusBannerCard(
    uiState: GameUiState,
    palette: BoardThemePalette,
) {
    val activeColor = uiState.activePlayer.color
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                liveRegion = LiveRegionMode.Polite
            },
        shape = RoundedCornerShape(14.dp),
        color = palette.hudSurfaceColor,
        border = BorderStroke(1.6.dp, activeColor.fillColor),
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TokenMarkerSwatch(color = activeColor, sizeDp = 18)
            Text(
                text = uiState.statusBanner,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = palette.hudPrimaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = activeColor.tintColor,
            ) {
                Text(
                    text = "T${uiState.totalTurns}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A1C1E),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun BottomGameControlsBar(
    uiState: GameUiState,
    palette: BoardThemePalette,
    onToggleSpeed: () -> Unit,
    onToggleSound: () -> Unit,
) {
    val isFast = uiState.animationSpeed == AnimationSpeed.FAST
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Recent Rolls strip (last 3 rolls rendered as mini 3D die faces)
        Surface(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp),
            shape = RoundedCornerShape(14.dp),
            color = palette.hudSurfaceColor,
            border = BorderStroke(1.3.dp, palette.hudSurfaceBorderColor),
            shadowElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Rolls",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.hudSecondaryText,
                )
                if (uiState.recentRolls.isEmpty()) {
                    Text(
                        text = "None yet",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.hudSecondaryText,
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        uiState.recentRolls.forEach { rollItem ->
                            val seatColor = uiState.players.getOrNull(rollItem.seat)?.color?.fillColor
                                ?: palette.dieBorderColor
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(seatColor)
                                        .border(1.dp, palette.pawnOutlineColor, CircleShape),
                                )
                                PhysicalDiceFaceCanvas(
                                    value = rollItem.value,
                                    faceColor = palette.dieFaceBackground,
                                    borderColor = palette.dieBorderColor,
                                    pipColor = palette.diePipColor,
                                    lipColor = palette.dieLipColor,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1x / 2x Speed toggle
        Game3DIconButton(
            onClick = onToggleSpeed,
            containerColor = if (isFast) palette.primaryActionColor else palette.hudSurfaceColor,
            contentColor = if (isFast) palette.onPrimaryActionText else palette.hudPrimaryText,
            lipColor = if (isFast) palette.primaryActionLipColor else palette.hudSurfaceLipColor,
            borderColor = if (isFast) palette.primaryActionLipColor else palette.hudSurfaceBorderColor,
            reduceMotion = uiState.reduceMotion,
            modifier = Modifier.semantics {
                contentDescription = "Animation speed ${if (isFast) "2x" else "1x"}"
            },
        ) {
            Text(
                text = if (isFast) "2x" else "1x",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        // Thumb-friendly Sound toggle
        Game3DIconButton(
            onClick = onToggleSound,
            containerColor = palette.hudSurfaceColor,
            contentColor = palette.hudPrimaryText,
            lipColor = palette.hudSurfaceLipColor,
            borderColor = palette.hudSurfaceBorderColor,
            reduceMotion = uiState.reduceMotion,
            modifier = Modifier.semantics {
                contentDescription = if (uiState.soundEnabled) "Sound on" else "Sound off"
            },
        ) {
            SoundSpeakerIcon(muted = !uiState.soundEnabled, tint = palette.hudPrimaryText, size = 20.dp)
        }
    }
}

@Composable
private fun PlayerHudStrip(
    uiState: GameUiState,
    twoColumnGrid: Boolean,
) {
    if (twoColumnGrid) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            uiState.players.chunked(2).forEach { rowPlayers ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowPlayers.forEach { player ->
                        val rankIndex = uiState.displayedFinishedSeats.indexOf(player.seat)
                        PlayerHudChip(
                            player = player,
                            finishedCount = uiState.snapshot.perSeatFinishedCounts[player.seat],
                            isCurrentTurn = uiState.displayedCurrentSeat == player.seat,
                            rank = if (rankIndex >= 0) rankIndex + 1 else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowPlayers.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            uiState.players.forEach { player ->
                val rankIndex = uiState.displayedFinishedSeats.indexOf(player.seat)
                PlayerHudChip(
                    player = player,
                    finishedCount = uiState.snapshot.perSeatFinishedCounts[player.seat],
                    isCurrentTurn = uiState.displayedCurrentSeat == player.seat,
                    rank = if (rankIndex >= 0) rankIndex + 1 else null,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ActiveDicePanel(
    uiState: GameUiState,
    palette: BoardThemePalette,
    onRoll: () -> Unit,
) {
    val activePlayer = uiState.activePlayer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.hudSurfaceColor,
        border = BorderStroke(1.5.dp, activePlayer.color.fillColor.copy(alpha = 0.78f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TokenMarkerSwatch(color = activePlayer.color, sizeDp = 28)
                Column {
                    Text(
                        text = activePlayer.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.hudPrimaryText,
                    )
                    Text(
                        text = when {
                            !uiState.isHumanTurn -> if (uiState.isBotThinking) {
                                "${activePlayer.name} is thinking..."
                            } else {
                                "${possessiveTurnLabel(activePlayer.name)}..."
                            }
                            uiState.isPlayingEvents || uiState.isAutoPlaying -> "Playing move..."
                            uiState.snapshot.phase == GamePhase.AwaitingRoll -> "Tap Roll to cast the die"
                            uiState.snapshot.phase == GamePhase.AwaitingMove -> "Tap a highlighted token"
                            else -> "Match complete"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.hudSecondaryText,
                    )
                }
            }

            DiceControlButton(
                value = uiState.diceValue,
                isRolling = uiState.isRollingDice,
                enabled = uiState.canRoll,
                activeColor = activePlayer.color,
                playerName = activePlayer.name,
                onRoll = onRoll,
            )
        }
    }
}

@Composable
private fun PauseDialog(
    animationSpeed: AnimationSpeed,
    autoPlaySingleMove: Boolean,
    boardTheme: BoardTheme,
    onResume: () -> Unit,
    onSelectSpeed: (AnimationSpeed) -> Unit,
    onToggleAutoPlay: (Boolean) -> Unit,
    onSelectTheme: (BoardTheme) -> Unit,
    onRestart: () -> Unit,
    onQuitToHome: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onResume,
        title = { Text("Match Paused") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Animation Speed",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnimationSpeed.entries.forEach { speed ->
                        FilterChip(
                            selected = animationSpeed == speed,
                            onClick = { onSelectSpeed(speed) },
                            label = { Text(speed.label) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }
                Text(
                    text = "Board Theme",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BoardTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = boardTheme == theme,
                            onClick = { onSelectTheme(theme) },
                            label = { Text(theme.displayName) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Auto-play single legal move",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = autoPlaySingleMove,
                        onCheckedChange = onToggleAutoPlay,
                    )
                }
                OutlinedButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Restart Match")
                }
                TextButton(
                    onClick = onQuitToHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Quit to Home")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onResume,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Resume")
            }
        },
    )
}
