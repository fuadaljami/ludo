package ludo.app.ui.board

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
import ludo.app.model.BoardTheme
import ludo.app.model.LudoColor
import ludo.app.model.PlayerController
import ludo.app.model.PlayerUiInfo
import ludo.app.model.TokenMarker
import ludo.app.ui.game.CaptureEffectUi
import ludo.app.ui.game.GameUiState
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

    val pulseState: State<Float> = if (uiState.canSelectToken && legalTokenSet.isNotEmpty() && !uiState.reduceMotion) {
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

    val reusablePath = remember { Path() }
    val pawnHeadPath = remember { Path() }
    val pawnBasePath = remember { Path() }
    val boardSizeDp = with(density) { boardSizePx.toDp() }

    val boardDescription = remember(uiState.activePlayer, uiState.snapshot, legalTokenSet) {
        if (uiState.canSelectToken) {
            "${uiState.activePlayer.name}'s turn, rolled ${uiState.snapshot.pendingRoll}. " +
                "${legalTokenSet.size} movable token(s) highlighted."
        } else {
            "${uiState.activePlayer.name}'s turn. ${uiState.statusBanner}"
        }
    }
    val accessibilityActions = remember(uiState.canSelectToken, uiState.snapshot.legalMoves, uiState.displayedTokenSteps) {
        if (!uiState.canSelectToken) {
            emptyList()
        } else {
            uiState.snapshot.legalMoves.map { move ->
                val steps = uiState.displayedTokenSteps[move.token]
                val label = describeMoveChoice(
                    token = move.token,
                    steps = steps,
                    roll = uiState.snapshot.pendingRoll ?: 0,
                    board = geometry.board,
                )
                CustomAccessibilityAction(label = label) {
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
        Box(modifier = Modifier.fillMaxSize().then(staticBoardModifier))

        Canvas(modifier = Modifier.fillMaxSize()) {
            val pulse = pulseState.value
            drawCaptureBurst(
                geometry = geometry,
                palette = palette,
                captureEffect = uiState.captureEffect,
                players = uiState.players,
            )
            drawPawnTokens(
                tokens = renderedTokens,
                players = uiState.players,
                palette = palette,
                activeHopToken = uiState.activeHop?.token,
                showLegalPulse = uiState.canSelectToken,
                reduceMotion = uiState.reduceMotion,
                pulseProgress = pulse,
                markerPath = reusablePath,
                headPath = pawnHeadPath,
                basePath = pawnBasePath,
            )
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
                        isCurrentTurn = isCurrentTurn,
                        finishedCount = uiState.snapshot.perSeatFinishedCounts[player.seat],
                        rank = rank,
                        diceValue = uiState.diceValue,
                        isRollingDice = uiState.isRollingDice,
                        canRoll = uiState.canRoll && isCurrentTurn,
                        isBotThinking = uiState.isBotThinking && isCurrentTurn,
                        phase = uiState.snapshot.phase,
                        onRoll = onRoll,
                    )
                }
            }
        }

        val disambiguation = uiState.disambiguation
        if (disambiguation != null) {
            DisambiguationChooserOverlay(
                disambiguation = disambiguation,
                players = uiState.players,
                roll = uiState.snapshot.pendingRoll ?: 0,
                board = geometry.board,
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
    isCurrentTurn: Boolean,
    finishedCount: Int,
    rank: Int?,
    diceValue: Int?,
    isRollingDice: Boolean,
    canRoll: Boolean,
    isBotThinking: Boolean,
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
    val borderWidth = if (isCurrentTurn) 2.dp else 1.dp

    Surface(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(width = widthDp, height = heightDp)
            .padding(2.dp),
        shape = RoundedCornerShape(10.dp),
        color = cardColor,
        border = BorderStroke(borderWidth, borderColor),
        shadowElevation = if (isCurrentTurn) 3.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TokenMarkerSwatch(color = player.color, sizeDp = 14)
                    if (player.controller is PlayerController.Bot) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = player.color.fillColor.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "BOT",
                                fontSize = 8.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.yardLabelPrimary,
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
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
                val statusLabel = when {
                    rank != null -> "Rank #$rank"
                    isCurrentTurn && isBotThinking -> "Thinking"
                    isCurrentTurn && canRoll -> "Your roll"
                    isCurrentTurn && phase == GamePhase.AwaitingMove -> "Move"
                    else -> "$finishedCount/4 home"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    color = palette.yardLabelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isCurrentTurn) {
                InYardDieButton(
                    value = diceValue,
                    isRolling = isRollingDice,
                    enabled = canRoll,
                    activeColor = player.color,
                    playerName = player.name,
                    palette = palette,
                    onRoll = onRoll,
                )
            } else {
                Spacer(modifier = Modifier.size(2.dp))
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
    onRoll: () -> Unit,
) {
    val label = when {
        isRolling -> "Rolling dice for $playerName"
        enabled -> "Roll dice for $playerName"
        value != null -> "Dice showing $value"
        else -> "Dice ready"
    }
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
                borderColor = if (enabled) activeColor.fillColor else palette.dieBorderColor,
                pipColor = if (enabled) activeColor.fillColor else palette.diePipColor,
                modifier = Modifier.size(28.dp),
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
    val cornerRadius = cell * 0.55f
    val isRoyal = palette.theme == BoardTheme.ROYAL_COURTYARD
    val isRounded = palette.theme == BoardTheme.CLASSIC_ROUNDED || palette.theme == BoardTheme.CLEAN_DARK

    // 0. Backdrop (Turquoise water or tabletop/slate)
    drawRoundRect(
        color = palette.backdropColor,
        topLeft = Offset.Zero,
        size = Size(geometry.boardSizePx, geometry.boardSizePx),
        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
    )

    if (isRoyal) {
        drawWaterBackdropAccents(geometry, palette)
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
        val yardCorner = CornerRadius(cell * 0.42f, cell * 0.42f)

        drawRoundRect(
            color = yardFill,
            topLeft = Offset(yLeft, yTop),
            size = Size(yRight - yLeft, yBottom - yTop),
            cornerRadius = yardCorner,
        )

        if (isRoyal) {
            drawYardMandalaWatermark(
                center = Offset((yLeft + yRight) / 2f, (yTop + yBottom) / 2f),
                radius = (yRight - yLeft) * 0.46f,
                color = armColor.onFillColor.copy(alpha = 0.14f),
                path = path,
            )
            drawRoundRect(
                color = palette.boardFrameBorderColor,
                topLeft = Offset(yLeft, yTop),
                size = Size(yRight - yLeft, yBottom - yTop),
                cornerRadius = yardCorner,
                style = Stroke(width = 2.2f),
            )
        } else {
            // Crisp white double border for Classic Rounded & Clean Dark
            val inset = cell * 0.14f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(yLeft + inset, yTop + inset),
                size = Size(yRight - yLeft - inset * 2f, yBottom - yTop - inset * 2f),
                cornerRadius = CornerRadius(cell * 0.32f, cell * 0.32f),
                style = Stroke(width = 2.2f),
            )
            drawRoundRect(
                color = palette.boardFrameBorderColor,
                topLeft = Offset(yLeft, yTop),
                size = Size(yRight - yLeft, yBottom - yTop),
                cornerRadius = yardCorner,
                style = Stroke(width = 2f),
            )
        }

        // Inner yard card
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
            color = yardFill.copy(alpha = 0.72f),
            topLeft = Offset(innerLeft, innerTop),
            size = Size(innerRight - innerLeft, innerBottom - innerTop),
            cornerRadius = innerCorner,
            style = Stroke(width = 2f),
        )

        // Yard slot sockets (4 circular slots arranged in a clean row)
        val socketRadius = geometry.tokenRadiusPx * 1.15f
        for (slot in 0..3) {
            val center = geometry.yardSlotCenter(arm, slot)
            drawCircle(
                color = palette.yardSocketFill,
                radius = socketRadius,
                center = center,
            )
            drawCircle(
                color = yardFill,
                radius = socketRadius,
                center = center,
                style = Stroke(width = 2f),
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
            rounded = isRounded || isRoyal,
            cellSizePx = cell,
            path = path,
        )

        if (isStart) {
            val nextCenter = geometry.loopSquareCenter((absIndex + 1) % board.loop)
            if (isRounded) {
                drawDoubleChevron(
                    center = center,
                    target = nextCenter,
                    radius = cell * 0.24f,
                    color = armColors[startArm].onFillColor,
                    path = path,
                )
            } else {
                drawDirectionChevron(
                    center = center,
                    target = nextCenter,
                    radius = cell * 0.25f,
                    color = armColors[startArm].onFillColor,
                    path = path,
                )
            }
        } else if (isStar) {
            drawStarGlyph(
                center = center,
                outerRadius = cell * 0.30f,
                innerRadius = cell * 0.13f,
                color = palette.starIconColor,
                path = path,
            )
        } else if (absIndex in homeMouthSet) {
            // Find which arm's home column enters from this mouth square
            val mouthArm = (0 until board.arms).firstOrNull { arm ->
                ((board.start(arm) - 2 + board.loop) % board.loop) == absIndex
            }
            if (mouthArm != null) {
                val homeEntry = geometry.homeSquareCenter(mouthArm, 0)
                val arrowColor = armColors[mouthArm].fillColor
                if (isRounded) {
                    drawDoubleChevron(
                        center = center,
                        target = homeEntry,
                        radius = cell * 0.22f,
                        color = arrowColor,
                        path = path,
                    )
                } else {
                    drawDirectionChevron(
                        center = center,
                        target = homeEntry,
                        radius = cell * 0.24f,
                        color = arrowColor,
                        path = path,
                    )
                }
            }
        }
    }

    // 4. Home columns with arm-rotated directional arrows
    for (arm in 0 until board.arms) {
        val armColor = armColors[arm]
        val homeFill = if (arm in occupiedArms) armColor.fillColor else armColor.fillColor.copy(alpha = 0.48f)
        val finishCenter = geometry.finishCenter(arm)
        for (homeIndex in 0..4) {
            val quad = geometry.homeSquareQuad(arm, homeIndex)
            drawTileQuad(
                quad = quad,
                fillColor = homeFill,
                borderColor = palette.trackTileBorder,
                lipColor = null,
                rounded = isRounded || isRoyal,
                cellSizePx = cell,
                path = path,
            )
            if (homeIndex == 0 || homeIndex == 4) {
                val sqCenter = geometry.homeSquareCenter(arm, homeIndex)
                drawDirectionChevron(
                    center = sqCenter,
                    target = finishCenter,
                    radius = cell * 0.20f,
                    color = armColor.onFillColor.copy(alpha = 0.85f),
                    path = path,
                )
            }
        }
    }

    // 5. Center finish triangles with crisp white outlines
    for (arm in 0 until board.arms) {
        val armColor = armColors[arm]
        val finishFill = if (arm in occupiedArms) armColor.fillColor else armColor.fillColor.copy(alpha = 0.48f)
        setPathFromPolygon(path, geometry.finishTriangle(arm))
        drawPath(path = path, color = finishFill)
        drawPath(path = path, color = palette.centerFinishStroke, style = Stroke(width = 2.4f))
    }

    setPathFromPolygon(path, geometry.centerPolygon())
    drawPath(path = path, color = palette.centerFinishStroke, style = Stroke(width = 2.6f))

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
    )
    centers.forEachIndexed { idx, c ->
        val r = cell * (1.2f + idx * 0.45f)
        drawCircle(
            color = palette.backdropAccentColor.copy(alpha = 0.26f),
            radius = r,
            center = c,
            style = Stroke(width = 1.8f),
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
) {
    if (captureEffect == null) return
    val center = geometry.loopSquareCenter(captureEffect.absSquare)
    val victimColor = players.getOrNull(captureEffect.victimSeat)?.color?.fillColor ?: palette.legalHighlightGlow
    drawCircle(
        color = victimColor.copy(alpha = 0.34f),
        radius = geometry.cellSizePx * 0.72f,
        center = center,
    )
    drawCircle(
        color = palette.legalHighlightGlow,
        radius = geometry.cellSizePx * 0.56f,
        center = center,
        style = Stroke(width = 4f),
    )
}

/**
 * Draws tokens as clean, classic 2D vector Ludo pawns/pins (layered circular base, smooth
 * tapered pin silhouette, offset translucent shadow, specular highlight, crisp outline, and
 * distinct [TokenMarker] accessibility emblem) with zero per-frame allocations.
 */
private fun DrawScope.drawPawnTokens(
    tokens: List<RenderedToken>,
    players: List<PlayerUiInfo>,
    palette: BoardThemePalette,
    activeHopToken: Int?,
    showLegalPulse: Boolean,
    reduceMotion: Boolean,
    pulseProgress: Float,
    markerPath: Path,
    headPath: Path,
    basePath: Path,
) {
    val ordered = tokens.sortedWith(
        compareBy<RenderedToken> { it.token == activeHopToken }
            .thenBy { it.isLegal }
            .thenBy { it.token }
    )

    for (token in ordered) {
        val playerColor = players.getOrNull(token.seat)?.color ?: LudoColor.RED
        val center = token.centerPx
        val radius = token.radiusPx

        // Pulsing halo ring on legal tokens (static when reduceMotion is active)
        if (showLegalPulse && token.isLegal) {
            val ringScale = if (reduceMotion) 1.30f else 1.24f + 0.22f * pulseProgress
            val ringAlpha = if (reduceMotion) 0.95f else 0.55f + 0.45f * pulseProgress
            drawCircle(
                color = palette.legalHighlightGlow.copy(alpha = ringAlpha * 0.44f),
                radius = radius * (ringScale + 0.14f),
                center = center,
            )
            drawCircle(
                color = palette.legalHighlightRing.copy(alpha = ringAlpha),
                radius = radius * ringScale,
                center = center,
                style = Stroke(width = 3.2f),
            )
        }

        val baseCenter = Offset(center.x, center.y + radius * 0.18f)
        val baseRadius = radius * 0.96f
        val headCenter = Offset(center.x, center.y - radius * 0.22f)
        val headRadius = radius * 0.68f

        // 1. Offset translucent drop shadow (no blur)
        drawCircle(
            color = palette.pawnShadowColor,
            radius = baseRadius * 1.02f,
            center = Offset(baseCenter.x + radius * 0.08f, baseCenter.y + radius * 0.16f),
        )

        // 2. Layered pawn circular base
        drawCircle(
            color = playerColor.fillColor,
            radius = baseRadius,
            center = baseCenter,
        )
        drawCircle(
            color = palette.pawnOutlineColor,
            radius = baseRadius,
            center = baseCenter,
            style = Stroke(width = (radius * 0.14f).coerceAtLeast(1.5f)),
        )

        // 3. Smooth tapered pin body bridging base to head
        basePath.rewind()
        basePath.moveTo(baseCenter.x - baseRadius * 0.72f, baseCenter.y)
        basePath.quadraticTo(
            center.x - headRadius * 0.52f,
            center.y,
            headCenter.x - headRadius * 0.88f,
            headCenter.y + headRadius * 0.18f,
        )
        basePath.lineTo(headCenter.x + headRadius * 0.88f, headCenter.y + headRadius * 0.18f)
        basePath.quadraticTo(
            center.x + headRadius * 0.52f,
            center.y,
            baseCenter.x + baseRadius * 0.72f,
            baseCenter.y,
        )
        basePath.close()
        drawPath(path = basePath, color = playerColor.fillColor)
        drawPath(
            path = basePath,
            color = palette.pawnOutlineColor,
            style = Stroke(width = (radius * 0.11f).coerceAtLeast(1.2f), join = StrokeJoin.Round),
        )

        // 4. Pawn crown/head
        drawCircle(
            color = playerColor.fillColor,
            radius = headRadius,
            center = headCenter,
        )
        // Subtle inner rim
        drawCircle(
            color = palette.pawnRimColor.copy(alpha = 0.75f),
            radius = headRadius * 0.90f,
            center = headCenter,
            style = Stroke(width = (radius * 0.09f).coerceAtLeast(1.1f)),
        )
        // Crisp outer outline
        drawCircle(
            color = palette.pawnOutlineColor,
            radius = headRadius,
            center = headCenter,
            style = Stroke(width = (radius * 0.13f).coerceAtLeast(1.4f)),
        )

        // 5. Specular highlight crescent on top-left of pawn head
        drawCircle(
            color = Color.White.copy(alpha = 0.36f),
            radius = headRadius * 0.24f,
            center = Offset(headCenter.x - headRadius * 0.34f, headCenter.y - headRadius * 0.34f),
        )

        // 6. Distinct geometric accessibility emblem centered on pawn head
        drawTokenMarker(
            marker = playerColor.marker,
            center = headCenter,
            radius = headRadius * 0.48f,
            color = playerColor.onFillColor,
            path = markerPath,
        )
    }
}

private fun DrawScope.drawTokenMarker(
    marker: TokenMarker,
    center: Offset,
    radius: Float,
    color: Color,
    path: Path,
) {
    when (marker) {
        TokenMarker.CIRCLE -> {
            drawCircle(
                color = color,
                radius = radius,
                center = center,
                style = Stroke(width = (radius * 0.42f).coerceAtLeast(1.6f)),
            )
        }
        TokenMarker.TRIANGLE -> {
            path.rewind()
            path.moveTo(center.x, center.y - radius)
            path.lineTo(center.x + radius * 0.9f, center.y + radius * 0.78f)
            path.lineTo(center.x - radius * 0.9f, center.y + radius * 0.78f)
            path.close()
            drawPath(path = path, color = color)
        }
        TokenMarker.DIAMOND -> {
            path.rewind()
            path.moveTo(center.x, center.y - radius)
            path.lineTo(center.x + radius, center.y)
            path.lineTo(center.x, center.y + radius)
            path.lineTo(center.x - radius, center.y)
            path.close()
            drawPath(path = path, color = color)
        }
        TokenMarker.SQUARE -> {
            val half = radius * 0.78f
            drawRect(
                color = color,
                topLeft = Offset(center.x - half, center.y - half),
                size = Size(half * 2f, half * 2f),
            )
        }
    }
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

private fun DrawScope.drawDoubleChevron(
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
    val shift = radius * 0.45f
    drawDirectionChevron(
        center = Offset(center.x - ux * shift, center.y - uy * shift),
        target = target,
        radius = radius * 0.78f,
        color = color,
        path = path,
    )
    drawDirectionChevron(
        center = Offset(center.x + ux * shift, center.y + uy * shift),
        target = target,
        radius = radius * 0.78f,
        color = color,
        path = path,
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
    roll: Int,
    board: BoardSpec,
    boardSizePx: Float,
    onSelect: (TapCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val cardWidthPx = with(density) { 184.dp.toPx() }
    val estimatedHeightPx = with(density) { (44 + disambiguation.candidates.size * 52).dp.toPx() }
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
            .widthIn(min = 168.dp, max = 208.dp),
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Choose token",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Close",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
            HorizontalDivider()
            disambiguation.candidates.forEach { candidate ->
                val seat = candidate.token / 4
                val playerColor = players.getOrNull(seat)?.color ?: LudoColor.RED
                val label = describeMoveChoice(
                    token = candidate.token,
                    steps = candidate.steps,
                    roll = roll,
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
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

private fun describeMoveChoice(
    token: Int,
    steps: Int,
    roll: Int,
    board: BoardSpec,
): String {
    val slotNumber = (token % 4) + 1
    return when {
        steps == 0 -> "Token $slotNumber: Yard -> Start"
        steps + roll >= board.finish -> "Token $slotNumber: Step $steps -> Home!"
        steps >= board.homeFirst -> "Token $slotNumber: Home ${steps - board.homeFirst + 1}"
        else -> "Token $slotNumber: Step $steps -> ${steps + roll}"
    }
}
