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
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import ludo.app.model.LudoColor
import ludo.app.model.PlayerUiInfo
import ludo.app.model.TokenMarker
import ludo.app.ui.game.CaptureEffectUi
import ludo.app.ui.game.GameUiState
import ludo.engine.BoardSpec
import ludo.engine.Move

private val BoardSurfaceColor = Color(0xFFFFFDF8)
private val BoardGridStrokeColor = Color(0xFF94A3B8)
private val StarSquareTint = Color(0xFFF3EFE3)
private val StarIconColor = Color(0xFF78716C)
private val LegalHighlightColor = Color(0xFF111827)
private val LegalHighlightGlow = Color(0xFFFBBF24)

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
 * Renders the Ludo board from [BoardGeometry] on a Jetpack Compose [Canvas] and handles
 * nearest-legal-token tap resolution and disambiguation popups.
 */
@Composable
fun LudoBoard(
    uiState: GameUiState,
    boardSizePx: Float,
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
    ) {
        computeRenderedTokens(
            geometry = geometry,
            seatArms = uiState.snapshot.seatArms,
            displayedTokenSteps = uiState.displayedTokenSteps,
            legalTokens = legalTokenSet,
            activeHop = uiState.activeHop,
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
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pulse = pulseState.value
            drawBoardBackground(
                geometry = geometry,
                armColors = armColors,
                occupiedArms = occupiedArms,
                path = reusablePath,
            )
            drawCaptureBurst(
                geometry = geometry,
                captureEffect = uiState.captureEffect,
                players = uiState.players,
            )
            drawTokens(
                tokens = renderedTokens,
                players = uiState.players,
                activeHopToken = uiState.activeHop?.token,
                showLegalPulse = uiState.canSelectToken,
                reduceMotion = uiState.reduceMotion,
                pulseProgress = pulse,
                path = reusablePath,
            )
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

private fun DrawScope.drawBoardBackground(
    geometry: BoardGeometry,
    armColors: List<LudoColor>,
    occupiedArms: Set<Int>,
    path: Path,
) {
    val board = geometry.board
    val cornerRadius = geometry.cellSizePx * 0.45f

    drawRoundRect(
        color = BoardSurfaceColor,
        topLeft = Offset.Zero,
        size = Size(geometry.boardSizePx, geometry.boardSizePx),
        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
    )

    // 1. Yards
    for (arm in 0 until board.arms) {
        val armColor = armColors[arm]
        val isActiveArm = arm in occupiedArms
        val yardFill = if (isActiveArm) armColor.fillColor else armColor.fillColor.copy(alpha = 0.42f)

        setPathFromPolygon(path, geometry.yardQuad(arm))
        drawPath(path = path, color = yardFill)
        drawPath(path = path, color = BoardGridStrokeColor, style = Stroke(width = 1.5f))

        // Inner white card
        val innerQuad = geometry.yardInnerQuad(arm)
        val innerLeft = innerQuad.minOf { it.x }
        val innerTop = innerQuad.minOf { it.y }
        val innerRight = innerQuad.maxOf { it.x }
        val innerBottom = innerQuad.maxOf { it.y }
        val innerCorner = geometry.cellSizePx * 0.35f
        drawRoundRect(
            color = BoardSurfaceColor,
            topLeft = Offset(innerLeft, innerTop),
            size = Size(innerRight - innerLeft, innerBottom - innerTop),
            cornerRadius = CornerRadius(innerCorner, innerCorner),
        )
        drawRoundRect(
            color = yardFill.copy(alpha = 0.7f),
            topLeft = Offset(innerLeft, innerTop),
            size = Size(innerRight - innerLeft, innerBottom - innerTop),
            cornerRadius = CornerRadius(innerCorner, innerCorner),
            style = Stroke(width = 2f),
        )

        // Yard slot sockets
        val socketRadius = geometry.tokenRadiusPx * 1.15f
        for (slot in 0..3) {
            val center = geometry.yardSlotCenter(arm, slot)
            drawCircle(
                color = armColor.tintColor,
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

    // 2. Main loop squares
    for (absIndex in 0 until board.loop) {
        val quad = geometry.loopSquareQuad(absIndex)
        val center = geometry.loopSquareCenter(absIndex)
        val isStart = absIndex % 13 == 0
        val isStar = absIndex % 13 == 8
        val startArm = absIndex / 13

        val fillColor = when {
            isStart -> {
                val base = armColors[startArm].fillColor
                if (startArm in occupiedArms) base else base.copy(alpha = 0.55f)
            }
            isStar -> StarSquareTint
            else -> BoardSurfaceColor
        }

        setPathFromPolygon(path, quad)
        drawPath(path = path, color = fillColor)
        drawPath(path = path, color = BoardGridStrokeColor, style = Stroke(width = 1.25f))

        if (isStart) {
            val nextCenter = geometry.loopSquareCenter((absIndex + 1) % board.loop)
            drawDirectionChevron(
                center = center,
                target = nextCenter,
                radius = geometry.cellSizePx * 0.24f,
                color = armColors[startArm].onFillColor,
                path = path,
            )
        } else if (isStar) {
            drawStarGlyph(
                center = center,
                outerRadius = geometry.cellSizePx * 0.30f,
                innerRadius = geometry.cellSizePx * 0.13f,
                color = StarIconColor,
                path = path,
            )
        }
    }

    // 3. Home columns
    for (arm in 0 until board.arms) {
        val armColor = armColors[arm]
        val homeFill = if (arm in occupiedArms) armColor.fillColor else armColor.fillColor.copy(alpha = 0.45f)
        for (homeIndex in 0..4) {
            setPathFromPolygon(path, geometry.homeSquareQuad(arm, homeIndex))
            drawPath(path = path, color = homeFill)
            drawPath(path = path, color = BoardGridStrokeColor, style = Stroke(width = 1.25f))
        }
    }

    // 4. Center finish triangles
    for (arm in 0 until board.arms) {
        val armColor = armColors[arm]
        val finishFill = if (arm in occupiedArms) armColor.fillColor else armColor.fillColor.copy(alpha = 0.45f)
        setPathFromPolygon(path, geometry.finishTriangle(arm))
        drawPath(path = path, color = finishFill)
        drawPath(path = path, color = BoardSurfaceColor, style = Stroke(width = 2f))
    }

    setPathFromPolygon(path, geometry.centerPolygon())
    drawPath(path = path, color = BoardGridStrokeColor, style = Stroke(width = 2f))

    // Outer board border
    drawRoundRect(
        color = BoardGridStrokeColor,
        topLeft = Offset.Zero,
        size = Size(geometry.boardSizePx, geometry.boardSizePx),
        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
        style = Stroke(width = 3f),
    )
}

private fun DrawScope.drawCaptureBurst(
    geometry: BoardGeometry,
    captureEffect: CaptureEffectUi?,
    players: List<PlayerUiInfo>,
) {
    if (captureEffect == null) return
    val center = geometry.loopSquareCenter(captureEffect.absSquare)
    val victimColor = players.getOrNull(captureEffect.victimSeat)?.color?.fillColor ?: LegalHighlightGlow
    drawCircle(
        color = victimColor.copy(alpha = 0.32f),
        radius = geometry.cellSizePx * 0.72f,
        center = center,
    )
    drawCircle(
        color = LegalHighlightGlow,
        radius = geometry.cellSizePx * 0.56f,
        center = center,
        style = Stroke(width = 4f),
    )
}

private fun DrawScope.drawTokens(
    tokens: List<RenderedToken>,
    players: List<PlayerUiInfo>,
    activeHopToken: Int?,
    showLegalPulse: Boolean,
    reduceMotion: Boolean,
    pulseProgress: Float,
    path: Path,
) {
    // Draw non-legal stationary tokens first, then legal tokens, then active hopping token on top.
    val ordered = tokens.sortedWith(
        compareBy<RenderedToken> { it.token == activeHopToken }
            .thenBy { it.isLegal }
            .thenBy { it.token }
    )

    for (token in ordered) {
        val playerColor = players.getOrNull(token.seat)?.color ?: LudoColor.RED
        val center = token.centerPx
        val radius = token.radiusPx

        // Pulsing ring on legal tokens
        if (showLegalPulse && token.isLegal) {
            val ringScale = if (reduceMotion) 1.32f else 1.24f + 0.22f * pulseProgress
            val ringAlpha = if (reduceMotion) 0.95f else 0.55f + 0.45f * pulseProgress
            drawCircle(
                color = LegalHighlightGlow.copy(alpha = ringAlpha * 0.45f),
                radius = radius * (ringScale + 0.14f),
                center = center,
            )
            drawCircle(
                color = LegalHighlightColor.copy(alpha = ringAlpha),
                radius = radius * ringScale,
                center = center,
                style = Stroke(width = 3.5f),
            )
        }

        // Drop shadow
        drawCircle(
            color = Color.Black.copy(alpha = 0.26f),
            radius = radius,
            center = Offset(center.x, center.y + radius * 0.14f),
        )

        // Token body
        drawCircle(
            color = playerColor.fillColor,
            radius = radius,
            center = center,
        )

        // Crisp contrasting rim
        drawCircle(
            color = Color.White,
            radius = radius,
            center = center,
            style = Stroke(width = (radius * 0.18f).coerceAtLeast(2f)),
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.2f),
        )

        // Color-blind-safe geometric emblem
        drawTokenMarker(
            marker = playerColor.marker,
            center = center,
            radius = radius * 0.44f,
            color = playerColor.onFillColor,
            path = path,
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
                style = Stroke(width = (radius * 0.42f).coerceAtLeast(2f)),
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
    val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / len
    val uy = dy / len
    val px = -uy
    val py = ux

    path.rewind()
    path.moveTo(center.x - ux * radius * 0.5f + px * radius * 0.7f, center.y - uy * radius * 0.5f + py * radius * 0.7f)
    path.lineTo(center.x + ux * radius * 0.7f, center.y + uy * radius * 0.7f)
    path.lineTo(center.x - ux * radius * 0.5f - px * radius * 0.7f, center.y - uy * radius * 0.5f - py * radius * 0.7f)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round),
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
