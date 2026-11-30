package ludo.app.ui.board

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import ludo.app.model.AvatarStyle
import ludo.app.model.BoardTheme
import ludo.app.model.LudoColor
import ludo.app.model.PlayerController
import ludo.app.model.PlayerUiInfo
import ludo.app.model.possessiveTurnLabel
import ludo.app.ui.components.EmojiSpeechBubble
import ludo.app.ui.components.PlayerAvatarMedallion
import ludo.app.ui.components.rememberReduceMotion
import ludo.app.ui.game.CaptureEffectUi
import ludo.app.ui.game.GameUiState
import ludo.app.ui.game.HomeFinishEffectUi
import ludo.app.ui.game.PlayerReaction
import ludo.app.ui.game.PlayerReactionUi
import ludo.engine.BoardSpec
import ludo.engine.GamePhase
import ludo.engine.Move

private val MIN_IN_YARD_HUD_WIDTH = 104.dp
private val MIN_IN_YARD_HUD_HEIGHT = 64.dp

/**
 * Returns `true` when [geometry] provides an in-yard HUD region with enough space for a
 * >= 48 dp die, legible player label, and 4 non-overlapping yard token slots.
 */
fun canUseInYardHud(
    geometry: BoardGeometry,
    densityPxPerDp: Float,
): Boolean {
    if (geometry.board.arms != 4 || densityPxPerDp <= 0f) return false
    val rect = geometry.yardHudBounds(0) ?: return false
    val widthDp = rect.width / densityPxPerDp
    val heightDp = rect.height / densityPxPerDp
    return widthDp >= MIN_IN_YARD_HUD_WIDTH.value && heightDp >= MIN_IN_YARD_HUD_HEIGHT.value
}

/**
 * Assigns a distinct [LudoColor] to every arm of the board (`0 until arms`), prioritizing the
 * active players' chosen colors and filling unoccupied arms with remaining palette colors.
 */
fun armColorsForBoard(arms: Int, players: List<PlayerUiInfo>): List<LudoColor> {
    val result = arrayOfNulls<LudoColor>(arms)
    val used = HashSet<LudoColor>(players.size)
    for (player in players) {
        result[player.arm] = player.color
        used.add(player.color)
    }
    val remaining = LudoColor.entries.filter { it !in used }.iterator()
    for (arm in 0 until arms) {
        if (result[arm] == null && remaining.hasNext()) {
            result[arm] = remaining.next()
        }
    }
    return result.map { it ?: LudoColor.RED }
}

/**
 * Renders the Ludo board from [BoardGeometry] and [BoardThemePalette] on a cached Compose [Canvas],
 * overlays optional in-yard player HUDs (when space permits on 4-arm layouts), and handles
 * nearest-legal-token tap resolution and disambiguation popups.
 */
@Composable
fun LudoBoard(
    uiState: GameUiState,
    boardSizePx: Float,
    useInYardHud: Boolean,
    onRoll: () -> Unit,
    onBoardTap: (Offset, BoardGeometry, Float, Float) -> Unit,
    onSelectDisambiguatedMove: (Move) -> Unit,
    onDismissDisambiguation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val arms = uiState.snapshot.board.arms
    val geometry = remember(arms, boardSizePx) {
        createBoardGeometry(arms, boardSizePx)
    }
    val palette = remember(uiState.boardTheme) {
        BoardThemePalette.forTheme(uiState.boardTheme)
    }
    val touchRadiusPx = with(density) { DEFAULT_TOUCH_RADIUS_DP.dp.toPx() }
    val disambiguationDeltaPx = with(density) { DISAMBIGUATION_DELTA_DP.dp.toPx() }

    val armColors = remember(arms, uiState.players) {
        armColorsForBoard(arms, uiState.players)
    }
    val occupiedArms = remember(uiState.players) {
        uiState.players.mapTo(HashSet(uiState.players.size)) { it.arm }
    }
    val legalTokenSet = remember(uiState.snapshot.legalMoves, uiState.canSelectToken) {
        if (uiState.canSelectToken) {
            uiState.snapshot.legalMoves.mapTo(HashSet(uiState.snapshot.legalMoves.size)) { it.token }
        } else {
            emptySet()
        }
    }
    val renderedTokens = remember(
        geometry,
        uiState.snapshot.seatArms,
        uiState.displayedTokenSteps,
        legalTokenSet,
        uiState.activeHop,
        uiState.reduceMotion,
    ) {
        computeRenderedTokens(
            geometry = geometry,
            seatArms = uiState.snapshot.seatArms,
            displayedTokenSteps = uiState.displayedTokenSteps,
            legalTokens = legalTokenSet,
            activeHop = uiState.activeHop,
            reduceMotion = uiState.reduceMotion,
        )
    }

    val dynamicReduceMotion = rememberReduceMotion()
    val effectiveReduceMotion = uiState.reduceMotion || dynamicReduceMotion

    val pulseState: State<Float> = if (uiState.canSelectToken && legalTokenSet.isNotEmpty() && !effectiveReduceMotion) {
        val transition = rememberInfiniteTransition(label = "legal_token_pulse")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_progress",
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    val idleBouncePhase: State<Float> = if (uiState.canSelectToken && legalTokenSet.isNotEmpty() && !effectiveReduceMotion) {
        val transition = rememberInfiniteTransition(label = "legal_pawn_idle_bounce")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "idle_bounce_phase",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val captureAnim = remember { Animatable(0f) }
    LaunchedEffect(uiState.captureEffect?.id, effectiveReduceMotion) {
        if (uiState.captureEffect != null) {
            if (effectiveReduceMotion) {
                captureAnim.snapTo(1f)
            } else {
                captureAnim.snapTo(0f)
                captureAnim.animateTo(1f, animationSpec = tween(durationMillis = 320, easing = LinearEasing))
            }
        } else {
            captureAnim.snapTo(0f)
        }
    }

    val homeFinishAnim = remember { Animatable(0f) }
    LaunchedEffect(uiState.homeFinishEffect?.id, effectiveReduceMotion) {
        if (uiState.homeFinishEffect != null) {
            if (effectiveReduceMotion) {
                homeFinishAnim.snapTo(1f)
            } else {
                homeFinishAnim.snapTo(0f)
                homeFinishAnim.animateTo(1f, animationSpec = tween(durationMillis = 500, easing = LinearEasing))
            }
        } else {
            homeFinishAnim.snapTo(0f)
        }
    }

    val reusablePath = remember { Path() }
    val pawnHeadPath = remember { Path() }
    val pawnBasePath = remember { Path() }
    val boardSizeDp = with(density) { boardSizePx.toDp() }
    val shakeMaxPx = with(density) { 3.5.dp.toPx() }
    val idleBobMaxPx = with(density) { 3.5.dp.toPx() }

    val boardDescription = remember(uiState.activePlayer, uiState.snapshot, legalTokenSet) {
        val turnLead = possessiveTurnLabel(uiState.activePlayer.name)
        if (uiState.canSelectToken) {
            "$turnLead, rolled ${uiState.snapshot.pendingRoll}. " +
                "${legalTokenSet.size} movable token(s) highlighted."
        } else {
            "$turnLead. ${uiState.statusBanner}"
        }
    }
    val accessibilityActions = remember(uiState.canSelectToken, uiState.snapshot.legalMoves, uiState.displayedTokenSteps) {
        if (!uiState.canSelectToken) {
            emptyList()
        } else {
            uiState.snapshot.legalMoves.map { move ->
                val steps = uiState.displayedTokenSteps[move.token]
                val description = describeMoveChoice(
                    token = move.token,
                    steps = steps,
                    roll = uiState.snapshot.pendingRoll ?: 0,
                    snapshot = uiState.snapshot,
                    board = geometry.board,
                )
                CustomAccessibilityAction(label = description.label) {
                    onSelectDisambiguatedMove(move)
                    true
                }
            }
        }
    }

    val staticBoardModifier = remember(geometry, palette, armColors, occupiedArms) {
        Modifier.drawWithCache {
            val w = size.width.roundToInt().coerceAtLeast(1)
            val h = size.height.roundToInt().coerceAtLeast(1)
            val cachedBitmap = ImageBitmap(width = w, height = h)
            val canvas = ComposeCanvas(cachedBitmap)
            val canvasDrawScope = CanvasDrawScope()
            val cachePath = Path()
            canvasDrawScope.draw(
                density = this,
                layoutDirection = layoutDirection,
                canvas = canvas,
                size = Size(w.toFloat(), h.toFloat()),
            ) {
                drawBoardBackground(
                    geometry = geometry,
                    palette = palette,
                    armColors = armColors,
                    occupiedArms = occupiedArms,
                    path = cachePath,
                )
            }
            onDrawBehind {
                drawImage(cachedBitmap)
            }
        }
    }

    val boardSlabModifier = remember(geometry, palette) {
        Modifier.drawWithCache {
            val cell = geometry.cellSizePx
            val cornerRadius = CornerRadius(cell * 0.60f, cell * 0.60f)
            val lipDrop = (cell * 0.22f).coerceIn(5f, 14f)
            val framePad = (cell * 0.14f).coerceIn(3f, 8f)
            val slabTopLeft = Offset(-framePad, -framePad)
            val slabSize = Size(size.width + framePad * 2f, size.height + framePad * 2f)
            onDrawBehind {
                // Soft layered drop shadow over backdrop (no blur)
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.16f),
                    topLeft = Offset(slabTopLeft.x + framePad * 0.4f, slabTopLeft.y + lipDrop * 1.9f),
                    size = Size(slabSize.width + framePad * 0.4f, slabSize.height),
                    cornerRadius = cornerRadius,
                )
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.24f),
                    topLeft = Offset(slabTopLeft.x, slabTopLeft.y + lipDrop * 1.45f),
                    size = slabSize,
                    cornerRadius = cornerRadius,
                )
                // Raised 3D board slab bottom bevel lip
                drawRoundRect(
                    color = palette.boardSlabLipColor,
                    topLeft = Offset(slabTopLeft.x, slabTopLeft.y + lipDrop),
                    size = slabSize,
                    cornerRadius = cornerRadius,
                )
                // Main slab top rim
                drawRoundRect(
                    color = palette.boardFrameBorderColor,
                    topLeft = slabTopLeft,
                    size = slabSize,
                    cornerRadius = cornerRadius,
                )
            }
        }
    }

    Box(
        modifier = modifier
            .size(boardSizeDp)
            .semantics {
                contentDescription = boardDescription
                if (accessibilityActions.isNotEmpty()) {
                    customActions = accessibilityActions
                }
            }
            .pointerInput(uiState.canSelectToken, geometry, touchRadiusPx, disambiguationDeltaPx) {
                detectTapGestures { offset ->
                    if (uiState.disambiguation != null) {
                        onDismissDisambiguation()
                    }
                    if (uiState.canSelectToken) {
                        onBoardTap(offset, geometry, touchRadiusPx, disambiguationDeltaPx)
                    }
                }
            },
    ) {
        // Draw-phase micro-shake applied only to visual board container so tap coordinates never drift
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = captureAnim.value
                    if (!effectiveReduceMotion && uiState.captureEffect != null && t in 0.001f..0.38f) {
                        val damp = 1f - (t / 0.38f)
                        translationX = shakeMaxPx * damp * sin(t * 95f)
                        translationY = shakeMaxPx * 0.65f * damp * cos(t * 110f)
                    }
                }
                .then(boardSlabModifier),
        ) {
            Box(modifier = Modifier.fillMaxSize().then(staticBoardModifier))

            Canvas(modifier = Modifier.fillMaxSize()) {
                val pulse = pulseState.value
                val idleBob = if (uiState.canSelectToken && !effectiveReduceMotion) {
                    ((1f - cos(idleBouncePhase.value)) * 0.5f) * idleBobMaxPx
                } else {
                    0f
                }
                drawCaptureBurst(
                    geometry = geometry,
                    palette = palette,
                    captureEffect = uiState.captureEffect,
                    players = uiState.players,
                    progress = captureAnim.value,
                    reduceMotion = effectiveReduceMotion,
                    path = reusablePath,
                )
                drawHomeFinishSparkles(
                    geometry = geometry,
                    homeFinishEffect = uiState.homeFinishEffect,
                    progress = homeFinishAnim.value,
                    reduceMotion = effectiveReduceMotion,
                    path = reusablePath,
                )
                drawPawnTokens(
                    tokens = renderedTokens,
                    players = uiState.players,
                    palette = palette,
                    activeHopToken = uiState.activeHop?.token,
                    showLegalPulse = uiState.canSelectToken,
                    reduceMotion = effectiveReduceMotion,
                    pulseProgress = pulse,
                    idleBobOffsetPx = idleBob,
                    markerPath = reusablePath,
                    headPath = pawnHeadPath,
                    basePath = pawnBasePath,
                )
            }
        }

        if (useInYardHud) {
            uiState.players.forEach { player ->
                val hudRect = geometry.yardHudBounds(player.arm)
                if (hudRect != null) {
                    val isCurrentTurn = uiState.displayedCurrentSeat == player.seat
                    val rankIndex = uiState.displayedFinishedSeats.indexOf(player.seat)
                    val rank = if (rankIndex >= 0) rankIndex + 1 else null
                    InYardPlayerHud(
                        player = player,
                        hudRect = hudRect,
                        palette = palette,
                        avatarStyle = uiState.avatarStyle,
                        isLeader = uiState.leaderSeat == player.seat,
                        isCurrentTurn = isCurrentTurn,
                        finishedCount = uiState.snapshot.perSeatFinishedCounts[player.seat],
                        rank = rank,
                        diceValue = uiState.diceValue,
                        isRollingDice = uiState.isRollingDice,
                        canRoll = uiState.canRoll && isCurrentTurn,
                        isBotThinking = uiState.isBotThinking && isCurrentTurn,
                        reduceMotion = effectiveReduceMotion,
                        phase = uiState.snapshot.phase,
                        onRoll = onRoll,
                    )
                }
            }
        }

        // Animated comic-style pure-vector reaction popups anchored near each player's avatar
        uiState.players.forEach { player ->
            val hudRect = geometry.yardHudBounds(player.arm)
            val reactionUi = uiState.reactions[player.seat]
            if (hudRect != null) {
                InYardReactionOverlay(
                    hudRect = hudRect,
                    reactionUi = reactionUi,
                    reduceMotion = effectiveReduceMotion,
                )
            }
        }

        val disambiguation = uiState.disambiguation
        if (disambiguation != null) {
            DisambiguationChooserOverlay(
                disambiguation = disambiguation,
                players = uiState.players,
                snapshot = uiState.snapshot,
                roll = uiState.snapshot.pendingRoll ?: 0,
                board = geometry.board,
                palette = palette,
                boardSizePx = boardSizePx,
                onSelect = { candidate -> onSelectDisambiguatedMove(Move(candidate.token)) },
                onDismiss = onDismissDisambiguation,
            )
        }
    }
}

@Composable
private fun InYardPlayerHud(
    player: PlayerUiInfo,
    hudRect: Rect,
    palette: BoardThemePalette,
    avatarStyle: AvatarStyle,
    isLeader: Boolean,
    isCurrentTurn: Boolean,
    finishedCount: Int,
    rank: Int?,
    diceValue: Int?,
    isRollingDice: Boolean,
    canRoll: Boolean,
    isBotThinking: Boolean,
    reduceMotion: Boolean,
    phase: GamePhase,
    onRoll: () -> Unit,
) {
    val density = LocalDensity.current
    val widthDp: Dp = with(density) { hudRect.width.toDp() }
    val heightDp: Dp = with(density) { hudRect.height.toDp() }
    val xPx = hudRect.left.roundToInt()
    val yPx = hudRect.top.roundToInt()

    val cardColor = if (isCurrentTurn) palette.yardCardActiveBackground else palette.yardCardBackground
    val borderColor = if (isCurrentTurn) player.color.fillColor else palette.trackTileBorder.copy(alpha = 0.65f)
    val borderWidth = if (isCurrentTurn) 2.2.dp else 1.dp

    Surface(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(width = widthDp, height = heightDp)
            .padding(2.dp),
        shape = RoundedCornerShape(10.dp),
        color = cardColor,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = if (isCurrentTurn) 4.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PlayerAvatarMedallion(
                        color = player.color,
                        avatarStyle = avatarStyle,
                        size = 21.dp,
                        showLeaderCrown = isLeader,
                    )
                    if (player.controller is PlayerController.Bot) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = player.color.fillColor.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = player.controller.difficulty.shortLabel.uppercase(),
                                fontSize = 8.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.yardLabelPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = player.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (isCurrentTurn) FontWeight.Bold else FontWeight.SemiBold,
                    color = palette.yardLabelPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    // 4 mini home-progress dots
                    for (dot in 0 until 4) {
                        val isHome = dot < finishedCount
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isHome) player.color.fillColor else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (isHome) palette.pawnOutlineColor else palette.yardLabelSecondary.copy(alpha = 0.55f),
                                    shape = CircleShape,
                                ),
                        )
                    }
                    val microStatus = when {
                        rank != null -> "#$rank"
                        isCurrentTurn && isBotThinking -> "..."
                        isCurrentTurn && phase == GamePhase.AwaitingMove -> "Move"
                        else -> null
                    }
                    if (microStatus != null) {
                        Text(
                            text = microStatus,
                            fontSize = 8.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.yardLabelSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (isCurrentTurn) {
                InYardDieButton(
                    value = diceValue,
                    isRolling = isRollingDice,
                    enabled = canRoll,
                    activeColor = player.color,
                    playerName = player.name,
                    palette = palette,
                    reduceMotion = reduceMotion,
                    onRoll = onRoll,
                )
            } else {
                Spacer(modifier = Modifier.size(2.dp))
            }
        }
    }
}

@Composable
private fun InYardReactionOverlay(
    hudRect: Rect,
    reactionUi: PlayerReactionUi?,
    reduceMotion: Boolean,
) {
    val density = LocalDensity.current
    val badgeSize = 44.dp
    val badgeSizePx = with(density) { badgeSize.roundToPx() }
    val xPx = (hudRect.left + with(density) { 4.dp.toPx() }).roundToInt()
    val yPx = (hudRect.top - badgeSizePx * 0.64f).roundToInt()

    Box(
        modifier = Modifier.offset { IntOffset(xPx, yPx) },
    ) {
        AnimatedVisibility(
            visible = reactionUi != null,
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                // Snappy spring pop-in with overshoot (0 -> ~1.18 -> 1.0)
                scaleIn(
                    initialScale = 0f,
                    animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f),
                ) + fadeIn(tween(110))
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                scaleOut(tween(180)) + fadeOut(tween(180))
            },
        ) {
            if (reactionUi != null) {
                val reactionLabel = when (reactionUi.reaction) {
                    PlayerReaction.CAPTURED_VICTIM -> "Captured!"
                    PlayerReaction.CAPTURED_ATTACKER -> "Nice capture!"
                    PlayerReaction.PAWN_HOME -> "Reached home!"
                    PlayerReaction.ROLLED_SIX -> "Rolled a 6!"
                }
                EmojiSpeechBubble(
                    emoji = reactionUi.emoji,
                    contentDescriptionText = "$reactionLabel ${reactionUi.emoji}",
                    size = badgeSize,
                )
            }
        }
    }
}

@Composable
private fun InYardDieButton(
    value: Int?,
    isRolling: Boolean,
    enabled: Boolean,
    activeColor: LudoColor,
    playerName: String,
    palette: BoardThemePalette,
    reduceMotion: Boolean,
    onRoll: () -> Unit,
) {
    val label = when {
        isRolling -> "Rolling dice for $playerName"
        enabled -> "Roll dice for $playerName"
        value != null -> "Dice showing $value"
        else -> "Dice ready"
    }
    val tiltDeg by animateFloatAsState(
        targetValue = if (isRolling && !reduceMotion) {
            if ((value ?: 0) % 2 == 0) 9f else -9f
        } else {
            0f
        },
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 65),
        label = "die_tilt",
    )
    val scaleFactor by animateFloatAsState(
        targetValue = if (isRolling && !reduceMotion) 1.09f else 1f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 80),
        label = "die_scale",
    )

    Surface(
        onClick = onRoll,
        enabled = enabled,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
            },
        shape = RoundedCornerShape(10.dp),
        color = if (enabled) activeColor.tintColor else palette.hudSurfaceColor,
        border = BorderStroke(
            width = if (enabled) 2.dp else 1.dp,
            color = if (enabled) activeColor.fillColor else palette.hudSurfaceBorderColor,
        ),
        shadowElevation = if (enabled) 3.dp else 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            PhysicalDiceFaceCanvas(
                value = value,
                faceColor = palette.dieFaceBackground,
                borderColor = palette.dieBorderColor,
                pipColor = palette.diePipColor,
                lipColor = palette.dieLipColor,
                modifier = Modifier
                    .size(30.dp)
                    .scale(scaleFactor)
                    .graphicsLayer { rotationZ = tiltDeg },
            )
            Text(
                text = when {
                    isRolling -> "..."
                    enabled -> "Roll"
                    value != null -> "$value"
                    else -> "Wait"
                },
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) Color(0xFF1B1B1F) else palette.hudPrimaryText,
            )
        }
    }
}

private fun DrawScope.drawBoardBackground(
    geometry: BoardGeometry,
    palette: BoardThemePalette,
    armColors: List<LudoColor>,
    occupiedArms: Set<Int>,
    path: Path,
) {
    val board = geometry.board
    val cell = geometry.cellSizePx
    val cornerRadius = cell * 0.50f
    val isRoyal = palette.theme == BoardTheme.ROYAL_COURTYARD
    val isGolden = palette.theme == BoardTheme.GOLDEN_PARLOR

    // 0. Board Surface Base (Courtyard water or crisp classic white / golden parlor trim)
    drawRoundRect(
        color = palette.boardFrameColor,
        topLeft = Offset.Zero,
        size = Size(geometry.boardSizePx, geometry.boardSizePx),
        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
    )

    if (isRoyal) {
        drawWaterBackdropAccents(geometry, palette)
    } else {
        // Subtle 2.5D top-edge bevel highlight across the board slab
        drawRoundRect(
            color = palette.boardBevelHighlightColor,
            topLeft = Offset(2f, 2f),
            size = Size(geometry.boardSizePx - 4f, geometry.boardSizePx - 4f),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = 2.4f),
        )
    }

    // 1. Corner Yards
    for (arm in 0 until board.arms) {
        val armColor = armColors[arm]
        val isActiveArm = arm in occupiedArms
        val yardFill = if (isActiveArm) armColor.fillColor else armColor.fillColor.copy(alpha = 0.45f)

        val yardQuad = geometry.yardQuad(arm)
        val yLeft = yardQuad.minOf { it.x }
        val yTop = yardQuad.minOf { it.y }
        val yRight = yardQuad.maxOf { it.x }
        val yBottom = yardQuad.maxOf { it.y }
        val yardW = yRight - yLeft
        val yardH = yBottom - yTop
        val yardCorner = CornerRadius(cell * 0.42f, cell * 0.42f)

        // Subtle drop lip under each yard block
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.16f),
            topLeft = Offset(yLeft, yTop + cell * 0.08f),
            size = Size(yardW, yardH),
            cornerRadius = yardCorner,
        )

        drawRoundRect(
            color = yardFill,
            topLeft = Offset(yLeft, yTop),
            size = Size(yardW, yardH),
            cornerRadius = yardCorner,
        )

        // Glossy top sheen across upper quarter of yard
        drawRoundRect(
            color = Color.White.copy(alpha = if (isActiveArm) 0.16f else 0.08f),
            topLeft = Offset(yLeft + cell * 0.08f, yTop + cell * 0.06f),
            size = Size(yardW - cell * 0.16f, yardH * 0.24f),
            cornerRadius = CornerRadius(cell * 0.34f, cell * 0.34f),
        )

        if (isRoyal) {
            drawYardMandalaWatermark(
                center = Offset((yLeft + yRight) / 2f, (yTop + yBottom) / 2f),
                radius = yardW * 0.46f,
                color = armColor.onFillColor.copy(alpha = 0.14f),
                path = path,
            )
            drawRoundRect(
                color = palette.boardFrameBorderColor,
                topLeft = Offset(yLeft, yTop),
                size = Size(yardW, yardH),
                cornerRadius = yardCorner,
                style = Stroke(width = 2.2f),
            )
        } else {
            // Crisp double inner frame for Classic Vibrant & Golden Parlor
            val inset = cell * 0.14f
            drawRoundRect(
                color = palette.yardInnerFrameColor.copy(alpha = if (isGolden) 0.88f else 0.92f),
                topLeft = Offset(yLeft + inset, yTop + inset),
                size = Size(yardW - inset * 2f, yardH - inset * 2f),
                cornerRadius = CornerRadius(cell * 0.32f, cell * 0.32f),
                style = Stroke(width = 2.4f),
            )
            drawRoundRect(
                color = palette.boardFrameBorderColor,
                topLeft = Offset(yLeft, yTop),
                size = Size(yardW, yardH),
                cornerRadius = yardCorner,
                style = Stroke(width = 2.2f),
            )
        }

        // Inner yard card with subtle recessed rim
        val innerQuad = geometry.yardInnerQuad(arm)
        val innerLeft = innerQuad.minOf { it.x }
        val innerTop = innerQuad.minOf { it.y }
        val innerRight = innerQuad.maxOf { it.x }
        val innerBottom = innerQuad.maxOf { it.y }
        val innerCorner = CornerRadius(cell * 0.32f, cell * 0.32f)

        drawRoundRect(
            color = palette.yardCardBackground,
            topLeft = Offset(innerLeft, innerTop),
            size = Size(innerRight - innerLeft, innerBottom - innerTop),
            cornerRadius = innerCorner,
        )
        drawRoundRect(
            color = yardFill.copy(alpha = 0.78f),
            topLeft = Offset(innerLeft, innerTop),
            size = Size(innerRight - innerLeft, innerBottom - innerTop),
            cornerRadius = innerCorner,
            style = Stroke(width = 2.2f),
        )

        // Yard slot sockets (4 recessed circular slots arranged in a clean row)
        val socketRadius = geometry.tokenRadiusPx * 1.15f
        for (slot in 0..3) {
            val center = geometry.yardSlotCenter(arm, slot)
            drawCircle(
                color = palette.yardSocketFill,
                radius = socketRadius,
                center = center,
            )
            // Subtle inner shadow at top edge of recessed socket
            drawArc(
                color = Color.Black.copy(alpha = 0.16f),
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(center.x - socketRadius * 0.88f, center.y - socketRadius * 0.88f),
                size = Size(socketRadius * 1.76f, socketRadius * 1.76f),
                style = Stroke(width = 2.2f, cap = StrokeCap.Round),
            )
            drawCircle(
                color = yardFill,
                radius = socketRadius,
                center = center,
                style = Stroke(width = 2.2f),
            )
        }
    }

    // 3. Main loop squares
    val homeMouthSet = HashSet<Int>(board.arms)
    for (arm in 0 until board.arms) {
        homeMouthSet.add((board.start(arm) - 2 + board.loop) % board.loop)
    }

    for (absIndex in 0 until board.loop) {
        val quad = geometry.loopSquareQuad(absIndex)
        val center = geometry.loopSquareCenter(absIndex)
        val isStart = absIndex % 13 == 0
        val isStar = absIndex % 13 == 8
        val startArm = absIndex / 13

        val fillColor = when {
            isStart -> {
                val base = armColors[startArm].fillColor
                if (startArm in occupiedArms) base else base.copy(alpha = 0.52f)
            }
            isStar -> palette.starTileBackground
            absIndex % 2 == 0 -> palette.trackTilePrimary
            else -> palette.trackTileAlternate
        }

        drawTileQuad(
            quad = quad,
            fillColor = fillColor,
            borderColor = palette.trackTileBorder,
            lipColor = palette.trackTileLipColor,
            rounded = true,
            cellSizePx = cell,
            path = path,
        )

        if (isStart) {
            val nextCenter = geometry.loopSquareCenter((absIndex + 1) % board.loop)
            drawStartDirectionArrow(
                center = center,
                target = nextCenter,
                radius = cell * 0.25f,
                color = armColors[startArm].onFillColor,
                path = path,
            )
        } else if (isStar) {
            drawStarGlyph(
                center = center,
                outerRadius = cell * 0.31f,
                innerRadius = cell * 0.14f,
                color = palette.starIconColor,
                path = path,
            )
        } else if (absIndex in homeMouthSet) {
            // Single crisp home-entry chevron on the outer edge square
            val mouthArm = (0 until board.arms).firstOrNull { arm ->
                ((board.start(arm) - 2 + board.loop) % board.loop) == absIndex
            }
            if (mouthArm != null) {
                val homeEntry = geometry.homeSquareCenter(mouthArm, 0)
                drawDirectionChevron(
                    center = center,
                    target = homeEntry,
                    radius = cell * 0.24f,
                    color = armColors[mouthArm].fillColor,
                    path = path,
                )
            }
        }
    }

    // 4. Home columns (clean colored tiles, no duplicate chevrons inside)
    for (arm in 0 until board.arms) {
        val armColor = armColors[arm]
        val homeFill = if (arm in occupiedArms) armColor.fillColor else armColor.fillColor.copy(alpha = 0.48f)
        for (homeIndex in 0..4) {
            val quad = geometry.homeSquareQuad(arm, homeIndex)
            drawTileQuad(
                quad = quad,
                fillColor = homeFill,
                borderColor = palette.trackTileBorder,
                lipColor = palette.trackTileLipColor?.copy(alpha = 0.55f),
                rounded = true,
                cellSizePx = cell,
                path = path,
            )
        }
    }

    // 5. Center finish triangles with sharp outlines and subtle inner bevel
    for (arm in 0 until board.arms) {
        val armColor = armColors[arm]
        val finishFill = if (arm in occupiedArms) armColor.fillColor else armColor.fillColor.copy(alpha = 0.48f)
        setPathFromPolygon(path, geometry.finishTriangle(arm))
        drawPath(path = path, color = finishFill)
        drawPath(path = path, color = palette.centerFinishStroke, style = Stroke(width = 2.6f, join = StrokeJoin.Round))
    }

    setPathFromPolygon(path, geometry.centerPolygon())
    drawPath(path = path, color = palette.centerFinishStroke, style = Stroke(width = 2.8f, join = StrokeJoin.Round))

    // Center golden/white finish medallion ring
    val centerPts = geometry.centerPolygon()
    if (centerPts.isNotEmpty()) {
        val cx = centerPts.sumOf { it.x.toDouble() }.toFloat() / centerPts.size
        val cy = centerPts.sumOf { it.y.toDouble() }.toFloat() / centerPts.size
        val centerPt = Offset(cx, cy)
        drawCircle(
            color = palette.centerFinishStroke,
            radius = cell * 0.34f,
            center = centerPt,
        )
        drawCircle(
            color = palette.boardFrameBorderColor,
            radius = cell * 0.34f,
            center = centerPt,
            style = Stroke(width = 2.0f),
        )
        drawStarGlyph(
            center = centerPt,
            outerRadius = cell * 0.22f,
            innerRadius = cell * 0.10f,
            color = Color(0xFFF59E0B),
            path = path,
        )
    }

    // 6. Royal Courtyard timber bridges linking each yard card to its arm's start square (geometry-derived)
    if (palette.bridgeWoodColor != null && palette.bridgePlankLineColor != null) {
        drawCourtyardBridges(
            geometry = geometry,
            woodColor = palette.bridgeWoodColor,
            plankLineColor = palette.bridgePlankLineColor,
            path = path,
        )
    }

    // 7. Outer board frame
    drawRoundRect(
        color = palette.boardFrameBorderColor,
        topLeft = Offset.Zero,
        size = Size(geometry.boardSizePx, geometry.boardSizePx),
        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
        style = Stroke(width = 3.2f),
    )
}

private fun DrawScope.drawWaterBackdropAccents(
    geometry: BoardGeometry,
    palette: BoardThemePalette,
) {
    val s = geometry.boardSizePx
    val cell = geometry.cellSizePx
    val centers = listOf(
        Offset(s * 0.5f, s * 0.5f),
        Offset(cell * 3f, cell * 7.5f),
        Offset(s - cell * 3f, cell * 7.5f),
        Offset(cell * 7.5f, cell * 3f),
        Offset(cell * 7.5f, s - cell * 3f),
    )
    centers.forEachIndexed { idx, c ->
        val r = cell * (1.1f + (idx % 3) * 0.42f)
        drawCircle(
            color = palette.backdropAccentColor.copy(alpha = 0.28f),
            radius = r,
            center = c,
            style = Stroke(width = 2.0f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.12f),
            radius = r * 0.72f,
            center = c,
            style = Stroke(width = 1.4f),
        )
    }
}

private fun DrawScope.drawYardMandalaWatermark(
    center: Offset,
    radius: Float,
    color: Color,
    path: Path,
) {
    drawCircle(
        color = color,
        radius = radius * 0.92f,
        center = center,
        style = Stroke(width = 2f),
    )
    val petals = 12
    for (i in 0 until petals) {
        val a0 = (2.0 * PI * i / petals).toFloat()
        val aMid = (2.0 * PI * (i + 0.5) / petals).toFloat()
        val inner = radius * 0.65f
        val outer = radius * 0.98f
        path.rewind()
        path.moveTo(center.x + cos(a0) * inner, center.y + sin(a0) * inner)
        path.lineTo(center.x + cos(aMid) * outer, center.y + sin(aMid) * outer)
        val a1 = (2.0 * PI * (i + 1) / petals).toFloat()
        path.lineTo(center.x + cos(a1) * inner, center.y + sin(a1) * inner)
        drawPath(path = path, color = color, style = Stroke(width = 1.5f))
    }
}

/**
 * Derives wooden-plank bridges from [BoardGeometry] arm coordinates (`start(arm)`, `start(arm) + 1`,
 * and `yardQuad(arm)` center) so both 4-arm and M6 5-arm boards inherit bridges cleanly.
 */
private fun DrawScope.drawCourtyardBridges(
    geometry: BoardGeometry,
    woodColor: Color,
    plankLineColor: Color,
    path: Path,
) {
    val board = geometry.board
    val cell = geometry.cellSizePx
    val halfWidth = cell * 0.38f

    for (arm in 0 until board.arms) {
        val startAbs = board.start(arm)
        val startCenter = geometry.loopSquareCenter(startAbs)
        val inwardCenter = geometry.loopSquareCenter((startAbs + 1) % board.loop)
        val yardVerts = geometry.yardQuad(arm)
        val yardCenter = Offset(
            x = yardVerts.sumOf { it.x.toDouble() }.toFloat() / yardVerts.size,
            y = yardVerts.sumOf { it.y.toDouble() }.toFloat() / yardVerts.size,
        )

        val inDx = inwardCenter.x - startCenter.x
        val inDy = inwardCenter.y - startCenter.y
        val inLen = hypot(inDx, inDy).coerceAtLeast(1f)
        val ux = inDx / inLen
        val uy = inDy / inLen

        // Perpendicular unit vector pointing from yard toward start square
        val p1x = -uy
        val p1y = ux
        val toStartX = startCenter.x - yardCenter.x
        val toStartY = startCenter.y - yardCenter.y
        val dot = p1x * toStartX + p1y * toStartY
        val latX = if (dot >= 0f) p1x else -p1x
        val latY = if (dot >= 0f) p1y else -p1y

        val bridgeEnd = Offset(startCenter.x - latX * (cell * 0.44f), startCenter.y - latY * (cell * 0.44f))
        val bridgeStart = Offset(startCenter.x - latX * (cell * 1.00f), startCenter.y - latY * (cell * 1.00f))

        path.rewind()
        path.moveTo(bridgeStart.x + ux * halfWidth, bridgeStart.y + uy * halfWidth)
        path.lineTo(bridgeEnd.x + ux * halfWidth, bridgeEnd.y + uy * halfWidth)
        path.lineTo(bridgeEnd.x - ux * halfWidth, bridgeEnd.y - uy * halfWidth)
        path.lineTo(bridgeStart.x - ux * halfWidth, bridgeStart.y - uy * halfWidth)
        path.close()

        drawPath(path = path, color = woodColor)
        drawPath(path = path, color = plankLineColor, style = Stroke(width = 2.0f))

        // Plank seams across the bridge deck
        for (p in 1..2) {
            val t = p / 3f
            val px = bridgeStart.x + (bridgeEnd.x - bridgeStart.x) * t
            val py = bridgeStart.y + (bridgeEnd.y - bridgeStart.y) * t
            drawLine(
                color = plankLineColor,
                start = Offset(px + ux * halfWidth, py + uy * halfWidth),
                end = Offset(px - ux * halfWidth, py - uy * halfWidth),
                strokeWidth = 1.6f,
            )
        }
    }
}

private fun DrawScope.drawTileQuad(
    quad: List<Offset>,
    fillColor: Color,
    borderColor: Color,
    lipColor: Color?,
    rounded: Boolean,
    cellSizePx: Float,
    path: Path,
) {
    val isAxisAligned = quad.size == 4 &&
        kotlin.math.abs(quad[0].y - quad[1].y) < 0.5f &&
        kotlin.math.abs(quad[1].x - quad[2].x) < 0.5f

    if (rounded && isAxisAligned) {
        val left = quad.minOf { it.x } + cellSizePx * 0.04f
        val top = quad.minOf { it.y } + cellSizePx * 0.04f
        val right = quad.maxOf { it.x } - cellSizePx * 0.04f
        val bottom = quad.maxOf { it.y } - cellSizePx * 0.04f
        val w = (right - left).coerceAtLeast(1f)
        val h = (bottom - top).coerceAtLeast(1f)
        val radius = CornerRadius(cellSizePx * 0.20f, cellSizePx * 0.20f)
        val lipOffset = if (lipColor != null) (cellSizePx * 0.09f).coerceIn(2f, 4f) else 0f

        if (lipColor != null && lipOffset > 0f) {
            drawRoundRect(
                color = lipColor,
                topLeft = Offset(left, top + lipOffset),
                size = Size(w, h),
                cornerRadius = radius,
            )
        }

        drawRoundRect(
            color = fillColor,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = radius,
            style = Stroke(width = 1.35f),
        )
    } else {
        setPathFromPolygon(path, quad)
        drawPath(path = path, color = fillColor)
        drawPath(path = path, color = borderColor, style = Stroke(width = 1.3f))
    }
}

private fun DrawScope.drawCaptureBurst(
    geometry: BoardGeometry,
    palette: BoardThemePalette,
    captureEffect: CaptureEffectUi?,
    players: List<PlayerUiInfo>,
    progress: Float,
    reduceMotion: Boolean,
    path: Path,
) {
    if (captureEffect == null) return
    val center = geometry.loopSquareCenter(captureEffect.absSquare)
    val victimColor = players.getOrNull(captureEffect.victimSeat)?.color?.fillColor ?: palette.legalHighlightGlow
    val cell = geometry.cellSizePx
    val t = if (reduceMotion) 0.5f else progress.coerceIn(0f, 1f)
    val fade = if (reduceMotion) 0.85f else (1f - t * 0.85f).coerceIn(0f, 1f)

    // Expanding shockwave ring derived strictly from geometry.loopSquareCenter
    val shockRadius = cell * (0.38f + 0.82f * t)
    drawCircle(
        color = victimColor.copy(alpha = 0.26f * fade),
        radius = shockRadius,
        center = center,
    )
    drawCircle(
        color = palette.legalHighlightGlow.copy(alpha = fade),
        radius = shockRadius,
        center = center,
        style = Stroke(width = (cell * 0.11f * fade).coerceAtLeast(2.2f)),
    )

    // Comic starburst polygon
    val starOuter = cell * (0.34f + 0.36f * sin(t * PI.toFloat()))
    val starInner = starOuter * 0.48f
    path.rewind()
    for (i in 0 until 16) {
        val rad = if (i % 2 == 0) starOuter else starInner
        val angle = (-PI / 2.0 + i * (PI / 8.0) + (if (reduceMotion) 0.0 else t * 0.6)).toFloat()
        val px = center.x + cos(angle) * rad
        val py = center.y + sin(angle) * rad
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path = path, color = Color(0xFFFBBF24).copy(alpha = 0.85f * fade))
    drawPath(
        path = path,
        color = Color(0xFF14181F).copy(alpha = fade),
        style = Stroke(width = 2.2f, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawHomeFinishSparkles(
    geometry: BoardGeometry,
    homeFinishEffect: HomeFinishEffectUi?,
    progress: Float,
    reduceMotion: Boolean,
    path: Path,
) {
    if (homeFinishEffect == null) return
    val centerPts = geometry.centerPolygon()
    if (centerPts.isEmpty()) return
    val cx = centerPts.sumOf { it.x.toDouble() }.toFloat() / centerPts.size
    val cy = centerPts.sumOf { it.y.toDouble() }.toFloat() / centerPts.size
    val center = Offset(cx, cy)
    val cell = geometry.cellSizePx

    if (reduceMotion) {
        drawCircle(
            color = Color(0xFFFDE047).copy(alpha = 0.85f),
            radius = cell * 0.62f,
            center = center,
            style = Stroke(width = 3.2f),
        )
        return
    }

    val t = progress.coerceIn(0f, 1f)
    val fade = (1f - t).coerceIn(0f, 1f)
    val sparkColors = listOf(Color(0xFFFDE047), Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFFFB7185))
    val count = 10
    for (i in 0 until count) {
        val angle = (2.0 * PI * i / count + t * 0.5).toFloat()
        val dist = cell * (0.28f + 1.05f * t)
        val sx = center.x + cos(angle) * dist
        val sy = center.y + sin(angle) * dist
        val rOuter = cell * (0.16f - 0.08f * t).coerceAtLeast(0.05f)
        val rInner = rOuter * 0.40f
        path.rewind()
        for (p in 0 until 8) {
            val rad = if (p % 2 == 0) rOuter else rInner
            val a = (-PI / 2.0 + p * (PI / 4.0)).toFloat()
            val px = sx + cos(a) * rad
            val py = sy + sin(a) * rad
            if (p == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        drawPath(path = path, color = sparkColors[i % sparkColors.size].copy(alpha = fade))
    }
}

/**
 * Draws tokens as taller standing 2.5D vector Ludo pawns sorted by Y-coordinate so lower rows
 * render on top of upper rows, with ground-plane legal halos drawn first, draw-phase idle bounce
 * on movable pawns (zero hitbox drift), and zero per-frame allocations.
 */
private fun DrawScope.drawPawnTokens(
    tokens: List<RenderedToken>,
    players: List<PlayerUiInfo>,
    palette: BoardThemePalette,
    activeHopToken: Int?,
    showLegalPulse: Boolean,
    reduceMotion: Boolean,
    pulseProgress: Float,
    idleBobOffsetPx: Float,
    markerPath: Path,
    headPath: Path,
    basePath: Path,
) {
    val ordered = sortTokensForDrawing(tokens, activeHopToken)

    // Pass 1: Ground-plane legal pulse halos beneath all standing pawns (anchored to tile coordinates)
    if (showLegalPulse) {
        val ringScale = if (reduceMotion) 1.34f else 1.24f + 0.22f * pulseProgress
        val ringAlpha = if (reduceMotion) 1.0f else 0.58f + 0.42f * pulseProgress
        val strokeWidth = if (reduceMotion) 3.8f else 3.0f
        for (token in ordered) {
            if (!token.isLegal) continue
            val baseCenter = Offset(token.centerPx.x, token.centerPx.y + token.radiusPx * 0.22f)
            val rx = token.radiusPx * (ringScale + 0.14f)
            val ry = rx * 0.72f
            drawOval(
                color = palette.legalHighlightGlow.copy(alpha = ringAlpha * 0.50f),
                topLeft = Offset(baseCenter.x - rx, baseCenter.y - ry),
                size = Size(rx * 2f, ry * 2f),
            )
            val irx = token.radiusPx * ringScale
            val iry = irx * 0.72f
            drawOval(
                color = palette.legalHighlightRing.copy(alpha = ringAlpha),
                topLeft = Offset(baseCenter.x - irx, baseCenter.y - iry),
                size = Size(irx * 2f, iry * 2f),
                style = Stroke(width = strokeWidth),
            )
        }
    }

    // Pass 2: Standing 2.5D pawns sorted by Y-coordinate (with draw-phase idle bounce for legal pawns)
    for (token in ordered) {
        val playerColor = players.getOrNull(token.seat)?.color ?: LudoColor.RED
        val bobY = if (showLegalPulse && token.isLegal && !reduceMotion && token.token != activeHopToken) {
            idleBobOffsetPx
        } else {
            0f
        }
        drawStandingPawn(
            center = Offset(token.centerPx.x, token.centerPx.y - bobY),
            radius = token.radiusPx,
            color = playerColor,
            outlineColor = palette.pawnOutlineColor,
            rimColor = palette.pawnRimColor,
            shadowColor = palette.pawnShadowColor,
            bodyPath = basePath,
            markerPath = markerPath,
            headPath = headPath,
        )
    }
}

private fun DrawScope.drawStartDirectionArrow(
    center: Offset,
    target: Offset,
    radius: Float,
    color: Color,
    path: Path,
) {
    val dx = target.x - center.x
    val dy = target.y - center.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / len
    val uy = dy / len
    val px = -uy
    val py = ux

    // Clean shaft + single crisp arrowhead
    drawLine(
        color = color,
        start = Offset(center.x - ux * radius * 0.85f, center.y - uy * radius * 0.85f),
        end = Offset(center.x + ux * radius * 0.65f, center.y + uy * radius * 0.65f),
        strokeWidth = 3.0f,
        cap = StrokeCap.Round,
    )
    path.rewind()
    path.moveTo(center.x + ux * radius * 0.05f + px * radius * 0.68f, center.y + uy * radius * 0.05f + py * radius * 0.68f)
    path.lineTo(center.x + ux * radius * 0.82f, center.y + uy * radius * 0.82f)
    path.lineTo(center.x + ux * radius * 0.05f - px * radius * 0.68f, center.y + uy * radius * 0.05f - py * radius * 0.68f)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 3.0f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawDirectionChevron(
    center: Offset,
    target: Offset,
    radius: Float,
    color: Color,
    path: Path,
) {
    val dx = target.x - center.x
    val dy = target.y - center.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / len
    val uy = dy / len
    val px = -uy
    val py = ux

    path.rewind()
    path.moveTo(center.x - ux * radius * 0.45f + px * radius * 0.7f, center.y - uy * radius * 0.45f + py * radius * 0.7f)
    path.lineTo(center.x + ux * radius * 0.65f, center.y + uy * radius * 0.65f)
    path.lineTo(center.x - ux * radius * 0.45f - px * radius * 0.7f, center.y - uy * radius * 0.45f - py * radius * 0.7f)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawStarGlyph(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
    path: Path,
) {
    path.rewind()
    val startAngle = -PI / 2.0
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = startAngle + i * (PI / 5.0)
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}

private fun setPathFromPolygon(path: Path, vertices: List<Offset>) {
    path.rewind()
    if (vertices.isEmpty()) return
    path.moveTo(vertices[0].x, vertices[0].y)
    for (i in 1 until vertices.size) {
        path.lineTo(vertices[i].x, vertices[i].y)
    }
    path.close()
}

@Composable
private fun DisambiguationChooserOverlay(
    disambiguation: TapResolution.Disambiguate,
    players: List<PlayerUiInfo>,
    snapshot: ludo.engine.GameSnapshot,
    roll: Int,
    board: BoardSpec,
    palette: BoardThemePalette,
    boardSizePx: Float,
    onSelect: (TapCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val cardWidthPx = with(density) { 232.dp.toPx() }
    val estimatedHeightPx = with(density) { (44 + disambiguation.candidates.size * 54).dp.toPx() }
    val paddingPx = with(density) { 8.dp.toPx() }

    val clampedX = (disambiguation.anchorPx.x - cardWidthPx / 2f)
        .coerceIn(paddingPx, (boardSizePx - cardWidthPx - paddingPx).coerceAtLeast(paddingPx))
    val preferAbove = disambiguation.anchorPx.y > estimatedHeightPx + paddingPx * 2f
    val rawY = if (preferAbove) {
        disambiguation.anchorPx.y - estimatedHeightPx - paddingPx
    } else {
        disambiguation.anchorPx.y + paddingPx * 2f
    }
    val clampedY = rawY.coerceIn(paddingPx, (boardSizePx - estimatedHeightPx - paddingPx).coerceAtLeast(paddingPx))

    Surface(
        modifier = Modifier
            .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
            .widthIn(min = 200.dp, max = 264.dp),
        shape = RoundedCornerShape(14.dp),
        color = palette.hudSurfaceColor,
        contentColor = palette.hudPrimaryText,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.5.dp, palette.primaryActionColor),
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Choose pawn",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.hudPrimaryText,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Close",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.primaryActionLipColor,
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
            HorizontalDivider(color = palette.hudSurfaceBorderColor.copy(alpha = 0.7f))
            disambiguation.candidates.forEach { candidate ->
                val seat = candidate.token / 4
                val playerColor = players.getOrNull(seat)?.color ?: LudoColor.RED
                val choice = describeMoveChoice(
                    token = candidate.token,
                    steps = candidate.steps,
                    roll = roll,
                    snapshot = snapshot,
                    board = board,
                )
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onSelect(candidate) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TokenMarkerSwatch(color = playerColor, sizeDp = 18)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = choice.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.hudPrimaryText,
                        )
                        if (choice.badges.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                choice.badges.forEach { badge ->
                                    MoveChoiceBadgePill(badge = badge, palette = palette)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class MoveChoiceBadge(val label: String) {
    CAPTURE("Capture"),
    SAFE_STAR("Safe Star"),
    HOME("Home"),
}

private data class MoveChoiceDescription(
    val label: String,
    val badges: List<MoveChoiceBadge>,
)

@Composable
private fun MoveChoiceBadgePill(
    badge: MoveChoiceBadge,
    palette: BoardThemePalette,
) {
    val (bgColor, textColor, borderColor) = when (badge) {
        MoveChoiceBadge.CAPTURE -> Triple(
            Color(0xFFFEE2E2),
            Color(0xFF991B1B),
            Color(0xFFFCA5A5),
        )
        MoveChoiceBadge.SAFE_STAR -> Triple(
            palette.starTileBackground,
            palette.starIconColor,
            palette.hudSurfaceBorderColor,
        )
        MoveChoiceBadge.HOME -> Triple(
            palette.primaryActionColor.copy(alpha = 0.22f),
            palette.onPrimaryActionText,
            palette.primaryActionColor,
        )
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Text(
            text = badge.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

private fun describeMoveChoice(
    token: Int,
    steps: Int,
    roll: Int,
    snapshot: ludo.engine.GameSnapshot,
    board: BoardSpec,
): MoveChoiceDescription {
    val seat = token / 4
    val arm = snapshot.seatArms.getOrElse(seat) { seat }
    val destSteps = if (steps == 0) 1 else steps + roll

    val label = when {
        steps == 0 -> "Pawn in Yard → Start"
        destSteps >= board.finish -> "Pawn on Step $steps → Home"
        steps >= board.homeFirst -> {
            val fromHome = steps - board.homeFirst + 1
            val toHome = destSteps - board.homeFirst + 1
            "Pawn on Home $fromHome → $toHome"
        }
        else -> "Pawn on Step $steps → $destSteps"
    }

    val badges = buildList {
        if (destSteps >= board.finish) {
            add(MoveChoiceBadge.HOME)
        } else if (destSteps in 1..board.mainLast) {
            val destAbs = board.absIndex(board.start(arm), destSteps)
            if (board.isSafe(destAbs)) {
                add(MoveChoiceBadge.SAFE_STAR)
            } else {
                val hasOpponent = snapshot.seatArms.indices.any { oppSeat ->
                    if (oppSeat == seat) return@any false
                    val oppArm = snapshot.seatArms[oppSeat]
                    (0 until 4).any { oppSlot ->
                        val oppSteps = snapshot.tokenSteps[oppSeat * 4 + oppSlot]
                        oppSteps in 1..board.mainLast &&
                            board.absIndex(board.start(oppArm), oppSteps) == destAbs
                    }
                }
                if (hasOpponent) {
                    add(MoveChoiceBadge.CAPTURE)
                }
            }
        }
    }

    return MoveChoiceDescription(label = label, badges = badges)
}
