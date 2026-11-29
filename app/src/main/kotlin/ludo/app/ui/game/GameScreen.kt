package ludo.app.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ludo.app.model.AnimationSpeed
import ludo.app.model.BoardTheme
import ludo.app.model.MatchResultsNav
import ludo.app.model.PlayerController
import ludo.app.model.possessiveTurnLabel
import ludo.app.ui.board.BoardThemePalette
import ludo.app.ui.board.DiceControlButton
import ludo.app.ui.board.LudoBoard
import ludo.app.ui.board.PhysicalDiceFaceCanvas
import ludo.app.ui.board.PlayerHudChip
import ludo.app.ui.board.TokenMarkerSwatch
import ludo.app.ui.board.canUseInYardHud
import ludo.app.ui.board.createBoardGeometry
import ludo.app.ui.components.Game3DButton
import ludo.app.ui.components.Game3DChoiceChip
import ludo.app.ui.components.Game3DIconButton
import ludo.app.ui.components.GamePanelCard
import ludo.app.ui.components.HomeHouseIcon
import ludo.app.ui.components.LocalUiClickSound
import ludo.app.ui.components.PauseBarsIcon
import ludo.app.ui.components.PlayTriangleIcon
import ludo.app.ui.components.ReplayIcon
import ludo.app.ui.components.SoundSpeakerIcon
import ludo.app.ui.components.StatCaptureIcon
import ludo.app.ui.components.ThemedAppBackdrop
import ludo.app.ui.components.ThemedGameSwitch
import ludo.app.ui.components.rememberReduceMotion
import ludo.app.ui.settings.BoardThemeSwatchPreview
import ludo.engine.GamePhase

@Composable
fun GameScreen(
    viewModel: GameViewModel,
    onQuitToHome: () -> Unit,
    onMatchCompleted: (MatchResultsNav) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val themePalette = remember(uiState.boardTheme) { BoardThemePalette.forTheme(uiState.boardTheme) }
    val dynamicReduceMotion = rememberReduceMotion()

    LaunchedEffect(dynamicReduceMotion) {
        viewModel.setReduceMotion(dynamicReduceMotion)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.setReduceMotion(dynamicReduceMotion)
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
                    val maxBoardSquare = minOf(maxHeight, (maxWidth - 248.dp).coerceAtLeast(200.dp))
                    val candidateSizePx = with(density) { maxBoardSquare.toPx() }.coerceAtLeast(120f)
                    val probeGeom = remember(arms, candidateSizePx) { createBoardGeometry(arms, candidateSizePx) }
                    val useInYard = canUseInYardHud(probeGeom, density.density)

                    val sidePanelReserve = if (useInYard) {
                        (maxWidth * 0.33f).coerceIn(244.dp, 324.dp)
                    } else {
                        (maxWidth * 0.44f).coerceIn(272.dp, 390.dp)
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
                                .widthIn(min = 240.dp, max = sidePanelReserve)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            TopHudBarRow(
                                uiState = uiState,
                                palette = themePalette,
                                compactText = true,
                                onPause = { viewModel.setPaused(true) },
                            )
                            if (!finalUseInYard) {
                                PlayerHudStrip(
                                    uiState = uiState,
                                    palette = themePalette,
                                    twoColumnGrid = true,
                                )
                                ActiveDicePanel(
                                    uiState = uiState,
                                    palette = themePalette,
                                    onRoll = viewModel::rollDice,
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f, fill = false))
                            LandscapeSideControlsSection(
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
                    // Portrait: single-row Top HUD (~52 dp) + Bottom Zone (~58 dp)
                    val standardReservedVertical = 122.dp
                    val wideBoardMaxSide = minOf(maxWidth - 6.dp, (maxHeight - standardReservedVertical).coerceAtLeast(220.dp))
                    val wideBoardSizePx = with(density) { wideBoardMaxSide.toPx() }.coerceAtLeast(120f)
                    val probeGeom = remember(arms, wideBoardSizePx) { createBoardGeometry(arms, wideBoardSizePx) }
                    val useInYard = canUseInYardHud(probeGeom, density.density)

                    val boardMaxSide = if (useInYard) {
                        wideBoardMaxSide
                    } else {
                        val fallbackReservedVertical = 248.dp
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
                            TopHudBarRow(
                                uiState = uiState,
                                palette = themePalette,
                                compactText = false,
                                onPause = { viewModel.setPaused(true) },
                            )
                            if (!useInYard) {
                                PlayerHudStrip(
                                    uiState = uiState,
                                    palette = themePalette,
                                    twoColumnGrid = false,
                                )
                            }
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
            palette = themePalette,
            reduceMotion = uiState.reduceMotion,
            onResume = { viewModel.setPaused(false) },
            onSelectSpeed = viewModel::setAnimationSpeed,
            onToggleAutoPlay = viewModel::setAutoPlaySingleMove,
            onSelectTheme = viewModel::setBoardTheme,
            onRestart = viewModel::restartMatch,
            onQuitToHome = onQuitToHome,
        )
    }
}

private fun formatBannerText(
    rawBanner: String,
    compact: Boolean,
): String {
    if (!compact) return rawBanner
    return rawBanner
        .replace(" — Roll the dice", " • Roll")
        .replace(" — Choose a token", " • Move")
        .replace(" — Bonus Roll!", " • Bonus!")
        .replace(" rolled ", " rolled ")
        .replace(" is thinking...", "...")
}

@Composable
private fun TopHudBarRow(
    uiState: GameUiState,
    palette: BoardThemePalette,
    compactText: Boolean,
    onPause: () -> Unit,
) {
    val activeColor = uiState.activePlayer.color
    val targetBannerColors = remember(activeColor, uiState.boardTheme) {
        BoardThemePalette.activeTurnBannerColors(activeColor, uiState.boardTheme)
    }
    val colorAnimSpec = remember(uiState.reduceMotion) {
        tween<Color>(durationMillis = if (uiState.reduceMotion) 0 else 240)
    }
    val bannerBg by animateColorAsState(
        targetValue = targetBannerColors.backgroundColor,
        animationSpec = colorAnimSpec,
        label = "banner_bg_color",
    )
    val bannerBorder by animateColorAsState(
        targetValue = targetBannerColors.borderColor,
        animationSpec = colorAnimSpec,
        label = "banner_border_color",
    )
    val bannerTextColor by animateColorAsState(
        targetValue = targetBannerColors.contentColor,
        animationSpec = colorAnimSpec,
        label = "banner_text_color",
    )
    val pillBg by animateColorAsState(
        targetValue = targetBannerColors.turnPillBackgroundColor,
        animationSpec = colorAnimSpec,
        label = "banner_pill_bg",
    )
    val pillText by animateColorAsState(
        targetValue = targetBannerColors.turnPillTextColor,
        animationSpec = colorAnimSpec,
        label = "banner_pill_text",
    )

    val isCaptureBanner = uiState.captureEffect != null ||
        uiState.statusBanner.contains("captured", ignoreCase = true)
    val displayBanner = remember(uiState.statusBanner, compactText) {
        formatBannerText(uiState.statusBanner, compactText)
    }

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
            reduceMotion = uiState.reduceMotion,
            modifier = Modifier.semantics { contentDescription = "Pause" },
        ) {
            PauseBarsIcon(tint = palette.hudPrimaryText, size = 20.dp)
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 46.dp)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                },
            shape = RoundedCornerShape(14.dp),
            color = bannerBg,
            contentColor = bannerTextColor,
            border = BorderStroke(1.8.dp, bannerBorder),
            shadowElevation = 3.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = if (compactText) 9.dp else 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compactText) 6.dp else 8.dp),
            ) {
                if (isCaptureBanner) {
                    StatCaptureIcon(tint = bannerTextColor, size = 18.dp)
                } else {
                    TokenMarkerSwatch(color = activeColor, sizeDp = 18)
                }
                Text(
                    text = displayBanner,
                    style = if (compactText) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = bannerTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = pillBg,
                ) {
                    Text(
                        text = "T${uiState.totalTurns}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = pillText,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LandscapeSideControlsSection(
    uiState: GameUiState,
    palette: BoardThemePalette,
    onToggleSpeed: () -> Unit,
    onToggleSound: () -> Unit,
) {
    val isFast = uiState.animationSpeed == AnimationSpeed.FAST
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RecentRollsPill(
            uiState = uiState,
            palette = palette,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Game3DIconButton(
                onClick = onToggleSpeed,
                containerColor = if (isFast) palette.primaryActionColor else palette.hudSurfaceColor,
                contentColor = if (isFast) palette.onPrimaryActionText else palette.hudPrimaryText,
                lipColor = if (isFast) palette.primaryActionLipColor else palette.hudSurfaceLipColor,
                borderColor = if (isFast) palette.primaryActionLipColor else palette.hudSurfaceBorderColor,
                reduceMotion = uiState.reduceMotion,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = "Animation speed ${if (isFast) "2x" else "1x"}"
                    },
            ) {
                Text(
                    text = if (isFast) "2x" else "1x",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }

            Game3DIconButton(
                onClick = onToggleSound,
                containerColor = palette.hudSurfaceColor,
                contentColor = palette.hudPrimaryText,
                lipColor = palette.hudSurfaceLipColor,
                borderColor = palette.hudSurfaceBorderColor,
                reduceMotion = uiState.reduceMotion,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = if (uiState.soundEnabled) "Mute sound" else "Unmute sound"
                    },
            ) {
                SoundSpeakerIcon(muted = !uiState.soundEnabled, tint = palette.hudPrimaryText, size = 20.dp)
            }
        }
    }
}

@Composable
private fun RecentRollsPill(
    uiState: GameUiState,
    palette: BoardThemePalette,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.defaultMinSize(minHeight = 46.dp),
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
        RecentRollsPill(
            uiState = uiState,
            palette = palette,
            modifier = Modifier.weight(1f),
        )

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

        // Single thumb-friendly Sound / Mute toggle
        Game3DIconButton(
            onClick = onToggleSound,
            containerColor = palette.hudSurfaceColor,
            contentColor = palette.hudPrimaryText,
            lipColor = palette.hudSurfaceLipColor,
            borderColor = palette.hudSurfaceBorderColor,
            reduceMotion = uiState.reduceMotion,
            modifier = Modifier.semantics {
                contentDescription = if (uiState.soundEnabled) "Mute sound" else "Unmute sound"
            },
        ) {
            SoundSpeakerIcon(muted = !uiState.soundEnabled, tint = palette.hudPrimaryText, size = 20.dp)
        }
    }
}

@Composable
private fun PlayerHudStrip(
    uiState: GameUiState,
    palette: BoardThemePalette,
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
                            palette = palette,
                            avatarStyle = uiState.avatarStyle,
                            isLeader = uiState.leaderSeat == player.seat,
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
                    palette = palette,
                    avatarStyle = uiState.avatarStyle,
                    isLeader = uiState.leaderSeat == player.seat,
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
                palette = palette,
            )
        }
    }
}

@Composable
private fun PauseDialog(
    animationSpeed: AnimationSpeed,
    autoPlaySingleMove: Boolean,
    boardTheme: BoardTheme,
    palette: BoardThemePalette,
    reduceMotion: Boolean,
    onResume: () -> Unit,
    onSelectSpeed: (AnimationSpeed) -> Unit,
    onToggleAutoPlay: (Boolean) -> Unit,
    onSelectTheme: (BoardTheme) -> Unit,
    onRestart: () -> Unit,
    onQuitToHome: () -> Unit,
) {
    Dialog(
        onDismissRequest = onResume,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            GamePanelCard(
                palette = palette,
                borderColor = palette.hudSurfaceBorderColor,
                cornerRadius = 22.dp,
                modifier = Modifier.widthIn(max = 420.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Match Paused",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.hudPrimaryText,
                    )

                    Text(
                        text = "Animation Speed",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.hudSecondaryText,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AnimationSpeed.entries.forEach { speed ->
                            Game3DChoiceChip(
                                selected = animationSpeed == speed,
                                onClick = { onSelectSpeed(speed) },
                                label = speed.label,
                                selectedColor = palette.primaryActionColor,
                                selectedTextColor = palette.onPrimaryActionText,
                                unselectedColor = Color(0xFFF1F5F9),
                                unselectedTextColor = Color(0xFF1E293B),
                                reduceMotion = reduceMotion,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Text(
                        text = "Board Theme",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.hudSecondaryText,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val playUiClick = LocalUiClickSound.current
                        BoardTheme.entries.forEach { theme ->
                            val isSelected = boardTheme == theme
                            val themePal = BoardThemePalette.forTheme(theme)
                            Surface(
                                onClick = {
                                    playUiClick()
                                    onSelectTheme(theme)
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    themePal.backdropColor.copy(alpha = 0.14f)
                                } else {
                                    Color(0xFFF8FAFC)
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 2.2.dp else 1.dp,
                                    color = if (isSelected) themePal.backdropColor else Color(0xFFCBD5E1),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .semantics {
                                        role = Role.RadioButton
                                        contentDescription = "Board theme ${theme.displayName}"
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    BoardThemeSwatchPreview(palette = themePal, modifier = Modifier.size(40.dp))
                                    Text(
                                        text = theme.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = Color(0xFF1A1C1E),
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isSelected) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = themePal.backdropColor,
                                        ) {
                                            Text(
                                                text = "Active",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = themePal.onBackdropTextPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }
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
                            fontWeight = FontWeight.SemiBold,
                            color = palette.hudPrimaryText,
                            modifier = Modifier.weight(1f),
                        )
                        ThemedGameSwitch(
                            checked = autoPlaySingleMove,
                            onCheckedChange = onToggleAutoPlay,
                            palette = palette,
                            modifier = Modifier.semantics {
                                contentDescription = "Auto-play single legal move"
                            },
                        )
                    }

                    Game3DButton(
                        onClick = onResume,
                        containerColor = palette.primaryActionColor,
                        contentColor = palette.onPrimaryActionText,
                        lipColor = palette.primaryActionLipColor,
                        borderColor = palette.primaryActionLipColor,
                        reduceMotion = reduceMotion,
                        minHeight = 50.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        PlayTriangleIcon(tint = palette.onPrimaryActionText, size = 18.dp)
                        Text(
                            text = "Resume",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.onPrimaryActionText,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Game3DButton(
                            onClick = onRestart,
                            containerColor = palette.secondaryActionColor,
                            contentColor = palette.onSecondaryActionText,
                            lipColor = palette.secondaryActionLipColor,
                            borderColor = palette.secondaryActionLipColor,
                            reduceMotion = reduceMotion,
                            minHeight = 48.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            ReplayIcon(tint = palette.onSecondaryActionText, size = 18.dp)
                            Text(
                                text = "Restart",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.onSecondaryActionText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Game3DButton(
                            onClick = onQuitToHome,
                            containerColor = Color(0xFFF1F5F9),
                            contentColor = Color(0xFF1E293B),
                            lipColor = Color(0xFFCBD5E1),
                            borderColor = Color(0xFF94A3B8),
                            reduceMotion = reduceMotion,
                            minHeight = 48.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            HomeHouseIcon(tint = Color(0xFF1E293B), size = 18.dp)
                            Text(
                                text = "Home",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E293B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
