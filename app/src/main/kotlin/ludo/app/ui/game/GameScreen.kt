package ludo.app.ui.game

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ludo.app.model.AnimationSpeed
import ludo.app.model.BoardTheme
import ludo.app.model.MatchResultsNav
import ludo.app.ui.board.BoardThemePalette
import ludo.app.ui.board.DiceControlButton
import ludo.app.ui.board.LudoBoard
import ludo.app.ui.board.PlayerHudChip
import ludo.app.ui.board.TokenMarkerSwatch
import ludo.app.ui.board.canUseInYardHud
import ludo.app.ui.board.createBoardGeometry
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = themePalette.backdropColor.copy(alpha = 0.14f),
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .padding(10.dp),
        ) {
            val density = LocalDensity.current
            val isLandscape = maxWidth > maxHeight
            val arms = uiState.snapshot.board.arms

            if (isLandscape) {
                val maxBoardSquare = minOf(maxHeight, (maxWidth - 220.dp).coerceAtLeast(200.dp))
                val candidateSizePx = with(density) { maxBoardSquare.toPx() }.coerceAtLeast(120f)
                val probeGeom = remember(arms, candidateSizePx) { createBoardGeometry(arms, candidateSizePx) }
                val useInYard = canUseInYardHud(probeGeom, density.density)

                val sidePanelReserve = if (useInYard) {
                    (maxWidth * 0.28f).coerceIn(210.dp, 300.dp)
                } else {
                    (maxWidth * 0.42f).coerceIn(260.dp, 380.dp)
                }
                val boardMaxSide = minOf(maxHeight, (maxWidth - sidePanelReserve - 12.dp).coerceAtLeast(220.dp))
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
                            .widthIn(min = 210.dp, max = sidePanelReserve)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TopActionRow(
                            onPause = { viewModel.setPaused(true) },
                            turnCount = uiState.totalTurns,
                            themeName = uiState.boardTheme.displayName,
                        )
                        StatusBannerCard(uiState = uiState)
                        if (!finalUseInYard) {
                            PlayerHudStrip(uiState = uiState, twoColumnGrid = true)
                            Spacer(modifier = Modifier.weight(1f, fill = false))
                            ActiveDicePanel(
                                uiState = uiState,
                                onRoll = viewModel::rollDice,
                            )
                        }
                    }
                }
            } else {
                // Portrait: try maximizing board with compact top bar + banner first; fall back if yard is too narrow
                val compactReservedVertical = 114.dp
                val wideBoardMaxSide = minOf(maxWidth, (maxHeight - compactReservedVertical).coerceAtLeast(220.dp))
                val wideBoardSizePx = with(density) { wideBoardMaxSide.toPx() }.coerceAtLeast(120f)
                val probeGeom = remember(arms, wideBoardSizePx) { createBoardGeometry(arms, wideBoardSizePx) }
                val useInYard = canUseInYardHud(probeGeom, density.density)

                val boardMaxSide = if (useInYard) {
                    wideBoardMaxSide
                } else {
                    val fallbackReservedVertical = 228.dp
                    minOf(maxWidth, (maxHeight - fallbackReservedVertical).coerceAtLeast(220.dp))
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
                        TopActionRow(
                            onPause = { viewModel.setPaused(true) },
                            turnCount = uiState.totalTurns,
                            themeName = uiState.boardTheme.displayName,
                        )
                        if (!useInYard) {
                            PlayerHudStrip(uiState = uiState, twoColumnGrid = false)
                        }
                        StatusBannerCard(uiState = uiState)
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

                    if (!useInYard) {
                        ActiveDicePanel(
                            uiState = uiState,
                            onRoll = viewModel::rollDice,
                        )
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
private fun TopActionRow(
    onPause: () -> Unit,
    turnCount: Int,
    themeName: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = "Turn $turnCount",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = themeName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = onPause,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Text("Pause")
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
private fun StatusBannerCard(uiState: GameUiState) {
    val activeColor = uiState.activePlayer.color
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, activeColor.fillColor.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TokenMarkerSwatch(color = activeColor, sizeDp = 16)
            Text(
                text = uiState.statusBanner,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ActiveDicePanel(
    uiState: GameUiState,
    onRoll: () -> Unit,
) {
    val activePlayer = uiState.activePlayer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.5.dp, activePlayer.color.fillColor.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                    )
                    Text(
                        text = when {
                            !uiState.isHumanTurn -> if (uiState.isBotThinking) {
                                "${activePlayer.name} is thinking..."
                            } else {
                                "${activePlayer.name}'s turn..."
                            }
                            uiState.isPlayingEvents || uiState.isAutoPlaying -> "Playing move..."
                            uiState.snapshot.phase == GamePhase.AwaitingRoll -> "Tap Roll to cast the die"
                            uiState.snapshot.phase == GamePhase.AwaitingMove -> "Tap a highlighted token"
                            else -> "Match complete"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
