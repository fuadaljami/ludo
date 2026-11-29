package ludo.app.ui.results

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import ludo.app.model.AvatarStyle
import ludo.app.model.BoardTheme
import ludo.app.model.LudoColor
import ludo.app.model.MatchResultsNav
import ludo.app.model.PlayerController
import ludo.app.model.winHeadlineLabel
import ludo.app.ui.board.BoardThemePalette
import ludo.app.ui.board.TokenMarkerSwatch
import ludo.app.ui.components.Game3DButton
import ludo.app.ui.components.GamePanelCard
import ludo.app.ui.components.HomeHouseIcon
import ludo.app.ui.components.MedalBadgeIcon
import ludo.app.ui.components.PlayerAvatarMedallion
import ludo.app.ui.components.ReplayIcon
import ludo.app.ui.components.SlidersTuneIcon
import ludo.app.ui.components.StatCaptureIcon
import ludo.app.ui.components.StatTurnsIcon
import ludo.app.ui.components.ThemedAppBackdrop
import ludo.app.ui.components.VictoryWinnerCrest
import ludo.app.ui.components.rememberReduceMotion

private data class ConfettiPiece(
    val startXFrac: Float,
    val startYFrac: Float,
    val dxFrac: Float,
    val dyFrac: Float,
    val color: Color,
    val sizeDp: Float,
    val spinDeg: Float,
    val isStar: Boolean,
)

private val CONFETTI_PIECES = listOf(
    ConfettiPiece(0.14f, 0.24f, -0.08f, 0.44f, Color(0xFFFBBF24), 10f, 180f, true),
    ConfettiPiece(0.24f, 0.16f, -0.06f, 0.52f, Color(0xFFD55E00), 9f, 240f, false),
    ConfettiPiece(0.36f, 0.14f, -0.02f, 0.48f, Color(0xFF009E73), 10f, 300f, true),
    ConfettiPiece(0.50f, 0.12f, 0.01f, 0.50f, Color(0xFF38BDF8), 9f, 210f, false),
    ConfettiPiece(0.64f, 0.14f, 0.04f, 0.46f, Color(0xFFE69F00), 10f, 270f, true),
    ConfettiPiece(0.76f, 0.18f, 0.07f, 0.50f, Color(0xFF0072B2), 9f, 195f, false),
    ConfettiPiece(0.86f, 0.24f, 0.08f, 0.42f, Color(0xFFFDE047), 11f, 320f, true),
    ConfettiPiece(0.20f, 0.30f, -0.10f, 0.38f, Color(0xFF34D399), 8f, 150f, false),
    ConfettiPiece(0.80f, 0.30f, 0.09f, 0.36f, Color(0xFFFB7185), 9f, 220f, false),
    ConfettiPiece(0.42f, 0.20f, -0.03f, 0.42f, Color(0xFFFBBF24), 8f, 260f, true),
    ConfettiPiece(0.58f, 0.20f, 0.03f, 0.40f, Color(0xFF60A5FA), 8f, 280f, true),
)

@Composable
fun ResultsScreen(
    summary: MatchResultsNav,
    onPlayAgain: () -> Unit,
    onChangeSetup: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    boardTheme: BoardTheme = BoardTheme.ROYAL_COURTYARD,
    avatarStyle: AvatarStyle = AvatarStyle.MASCOTS,
) {
    val winner = summary.standings.firstOrNull()
    val palette = remember(boardTheme) { BoardThemePalette.forTheme(boardTheme) }
    val reduceMotion = rememberReduceMotion()

    val confettiProgress = remember { Animatable(0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            confettiProgress.snapTo(1f)
        } else {
            confettiProgress.snapTo(0f)
            confettiProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2200, easing = LinearEasing),
            )
        }
    }

    ThemedAppBackdrop(palette = palette, modifier = modifier) {
        // Lightweight confetti / sparkle burst (static stars when reduceMotion is active)
        ConfettiSparkleOverlay(
            progress = confettiProgress.value,
            reduceMotion = reduceMotion,
            modifier = Modifier.fillMaxSize(),
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 460.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (winner != null) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Radial sunburst glow behind hero card
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp),
                            ) {
                                val center = Offset(size.width / 2f, size.height * 0.46f)
                                val maxR = size.minDimension * 0.85f
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFFFDE047).copy(alpha = 0.45f),
                                            Color(0xFFF59E0B).copy(alpha = 0.14f),
                                            Color.Transparent,
                                        ),
                                        center = center,
                                        radius = maxR,
                                    ),
                                    radius = maxR,
                                    center = center,
                                )
                            }

                            GamePanelCard(
                                palette = palette,
                                containerColor = winner.color.tintColor,
                                borderColor = winner.color.fillColor,
                                cornerRadius = 22.dp,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // VICTORY! ribbon
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFF59E0B),
                                        border = BorderStroke(1.5.dp, Color(0xFF78350F)),
                                    ) {
                                        Text(
                                            text = "VICTORY!",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF1A1200),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                        )
                                    }

                                    VictoryWinnerCrest(winnerColor = winner.color, size = 104.dp)

                                    Text(
                                        text = winHeadlineLabel(winner.name),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF1B1B1F),
                                    )

                                    val turnsText = "${summary.totalTurns} ${if (summary.totalTurns == 1) "turn" else "turns"}"
                                    val capturesText = "${summary.totalCaptures} ${if (summary.totalCaptures == 1) "capture" else "captures"}"
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        StatChip(
                                            icon = { StatTurnsIcon(tint = Color(0xFF1E293B), size = 16.dp) },
                                            label = turnsText,
                                        )
                                        StatChip(
                                            icon = { StatCaptureIcon(tint = Color(0xFFB45309), size = 16.dp) },
                                            label = capturesText,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    GamePanelCard(palette = palette, cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Standings",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.hudPrimaryText,
                            )
                            summary.standings.forEach { standing ->
                                val isWinnerRow = standing.rank == 1
                                val controller = standing.controller
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isWinnerRow) Color(0xFFFEF3C7) else Color(0xFFF8FAFC),
                                    border = BorderStroke(
                                        width = if (isWinnerRow) 1.5.dp else 1.dp,
                                        color = if (isWinnerRow) Color(0xFFF59E0B) else Color(0xFFE2E8F0),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        MedalBadgeIcon(rank = standing.rank, size = 26.dp)
                                        PlayerAvatarMedallion(
                                            color = standing.color,
                                            avatarStyle = avatarStyle,
                                            size = 28.dp,
                                        )
                                        if (controller is PlayerController.Bot) {
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = standing.color.fillColor.copy(alpha = 0.16f),
                                            ) {
                                                Text(
                                                    text = controller.difficulty.shortLabel.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color(0xFF1A1C1E),
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                        TokenMarkerSwatch(color = standing.color, sizeDp = 16)
                                        Text(
                                            text = standing.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isWinnerRow) FontWeight.Bold else FontWeight.SemiBold,
                                            color = Color(0xFF1A1C1E),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        HomeProgressDots(
                                            finishedCount = standing.finishedCount,
                                            color = standing.color,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Game3DButton(
                        onClick = onPlayAgain,
                        containerColor = Color(0xFF15803D),
                        contentColor = Color.White,
                        lipColor = Color(0xFF14532D),
                        borderColor = Color(0xFF052E16),
                        reduceMotion = reduceMotion,
                        minHeight = 54.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ReplayIcon(tint = Color.White, size = 22.dp)
                        Text(
                            text = "Play Again",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Game3DButton(
                            onClick = onChangeSetup,
                            containerColor = palette.secondaryActionColor,
                            contentColor = palette.onSecondaryActionText,
                            lipColor = palette.secondaryActionLipColor,
                            borderColor = palette.secondaryActionLipColor,
                            reduceMotion = reduceMotion,
                            minHeight = 50.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            SlidersTuneIcon(tint = palette.onSecondaryActionText, size = 20.dp)
                            Text(
                                text = "Change Setup",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.onSecondaryActionText,
                            )
                        }

                        Game3DButton(
                            onClick = onHome,
                            containerColor = palette.hudSurfaceColor,
                            contentColor = palette.hudPrimaryText,
                            lipColor = palette.hudSurfaceLipColor,
                            borderColor = palette.hudSurfaceBorderColor,
                            reduceMotion = reduceMotion,
                            minHeight = 50.dp,
                            modifier = Modifier.weight(0.72f),
                        ) {
                            HomeHouseIcon(tint = palette.hudPrimaryText, size = 20.dp)
                            Text(
                                text = "Home",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.hudPrimaryText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    icon: @Composable () -> Unit,
    label: String,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            icon()
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E293B),
            )
        }
    }
}

@Composable
private fun HomeProgressDots(
    finishedCount: Int,
    color: LudoColor,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until 4) {
            val isHome = i < finishedCount
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(if (isHome) color.fillColor else Color.White)
                    .border(
                        width = 1.5.dp,
                        color = if (isHome) Color(0xFF14181F) else Color(0xFF94A3B8),
                        shape = CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun ConfettiSparkleOverlay(
    progress: Float,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val starPath = remember { Path() }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val alpha = when {
            reduceMotion -> 0.72f
            progress < 0.75f -> 0.90f
            else -> ((1f - progress) / 0.25f).coerceIn(0f, 1f) * 0.90f
        }
        if (alpha <= 0.01f) return@Canvas

        for (piece in CONFETTI_PIECES) {
            val t = if (reduceMotion) 0.12f else progress
            val cx = w * (piece.startXFrac + piece.dxFrac * t)
            val cy = h * (piece.startYFrac + piece.dyFrac * t * t)
            val pxSize = piece.sizeDp.dp.toPx()
            val rot = if (reduceMotion) 0f else piece.spinDeg * t

            rotate(degrees = rot, pivot = Offset(cx, cy)) {
                if (piece.isStar) {
                    starPath.rewind()
                    val rOuter = pxSize * 0.65f
                    val rInner = rOuter * 0.42f
                    for (i in 0 until 8) {
                        val rad = if (i % 2 == 0) rOuter else rInner
                        val a = -PI / 2.0 + i * (PI / 4.0)
                        val px = cx + (cos(a) * rad).toFloat()
                        val py = cy + (sin(a) * rad).toFloat()
                        if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
                    }
                    starPath.close()
                    drawPath(path = starPath, color = piece.color.copy(alpha = alpha))
                } else {
                    drawRect(
                        color = piece.color.copy(alpha = alpha),
                        topLeft = Offset(cx - pxSize * 0.5f, cy - pxSize * 0.28f),
                        size = Size(pxSize, pxSize * 0.56f),
                    )
                }
            }
        }
    }
}
