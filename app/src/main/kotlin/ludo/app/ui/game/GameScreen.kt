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
import ludo.app.model.MatchResultsNav
import ludo.app.ui.board.DiceControlButton
import ludo.app.ui.board.LudoBoard
import ludo.app.ui.board.PlayerHudChip
import ludo.app.ui.board.TokenMarkerSwatch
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
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .padding(12.dp),
        ) {
            val density = LocalDensity.current
            val isLandscape = maxWidth > maxHeight

            if (isLandscape) {
                val sidePanelReserve = (maxWidth * 0.42f).coerceIn(260.dp, 380.dp)
                val boardMaxSide = minOf(maxHeight, (maxWidth - sidePanelReserve - 16.dp).coerceAtLeast(220.dp))
                val boardSizePx = with(density) { boardMaxSide.toPx() }.coerceAtLeast(120f)

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                            onBoardTap = viewModel::onBoardTap,
                            onSelectDisambiguatedMove = viewModel::playMove,
                            onDismissDisambiguation = viewModel::dismissDisambiguation,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .widthIn(min = 260.dp, max = 380.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TopActionRow(
                            onPause = { viewModel.setPaused(true) },
                            turnCount = uiState.totalTurns,
                        )
                        PlayerHudStrip(uiState = uiState, twoColumnGrid = true)
                        StatusBannerCard(uiState = uiState)
                        Spacer(modifier = Modifier.weight(1f, fill = false))
                        ActiveDicePanel(
                            uiState = uiState,
                            onRoll = viewModel::rollDice,
                        )
                    }
                }
            } else {
                val reservedVertical = 228.dp
                val boardMaxSide = minOf(maxWidth, (maxHeight - reservedVertical).coerceAtLeast(220.dp))
                val boardSizePx = with(density) { boardMaxSide.toPx() }.coerceAtLeast(120f)

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TopActionRow(
                            onPause = { viewModel.setPaused(true) },
                            turnCount = uiState.totalTurns,
                        )
                        PlayerHudStrip(uiState = uiState, twoColumnGrid = false)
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
                            onBoardTap = viewModel::onBoardTap,
                            onSelectDisambiguatedMove = viewModel::playMove,
                            onDismissDisambiguation = viewModel::dismissDisambiguation,
                        )
                    }

                    ActiveDicePanel(
                        uiState = uiState,
                        onRoll = viewModel::rollDice,
                    )
                }
            }
        }
    }

    if (uiState.isPaused) {
        PauseDialog(
            animationSpeed = uiState.animationSpeed,
            autoPlaySingleMove = uiState.autoPlaySingleMove,
            onResume = { viewModel.setPaused(false) },
            onSelectSpeed = viewModel::setAnimationSpeed,
            onToggleAutoPlay = viewModel::setAutoPlaySingleMove,
            onRestart = viewModel::restartMatch,
            onQuitToHome = onQuitToHome,
        )
    }
}

@Composable
private fun TopActionRow(
    onPause: () -> Unit,
    turnCount: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Turn $turnCount",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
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
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = uiState.statusBanner,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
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
    onResume: () -> Unit,
    onSelectSpeed: (AnimationSpeed) -> Unit,
    onToggleAutoPlay: (Boolean) -> Unit,
    onRestart: () -> Unit,
    onQuitToHome: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onResume,
        title = { Text("Match Paused") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
