package ludo.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import ludo.app.model.LudoColor
import ludo.app.ui.board.drawStandingPawn
import ludo.app.ui.game.PlayerReaction

@Composable
fun PassAndPlayIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Secondary player (slightly behind right)
        drawCircle(
            color = tint.copy(alpha = 0.80f),
            radius = w * 0.14f,
            center = Offset(w * 0.67f, h * 0.34f),
        )
        path.rewind()
        path.moveTo(w * 0.48f, h * 0.80f)
        path.quadraticTo(w * 0.67f, h * 0.50f, w * 0.88f, h * 0.80f)
        path.close()
        drawPath(path = path, color = tint.copy(alpha = 0.80f))

        // Primary player (foreground left)
        drawCircle(
            color = tint,
            radius = w * 0.17f,
            center = Offset(w * 0.36f, h * 0.31f),
        )
        path.rewind()
        path.moveTo(w * 0.12f, h * 0.84f)
        path.quadraticTo(w * 0.36f, h * 0.48f, w * 0.60f, h * 0.84f)
        path.close()
        drawPath(path = path, color = tint)
    }
}

@Composable
fun BotRobotIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    eyeCutoutColor: Color = Color(0xFF0F172A),
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.08f).coerceAtLeast(1.8f)

        // Antenna
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.14f),
            end = Offset(w * 0.50f, h * 0.28f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(color = tint, radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.13f))

        // Side ears
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.44f),
            size = Size(w * 0.10f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.82f, h * 0.44f),
            size = Size(w * 0.10f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
        )

        // Head body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.17f, h * 0.27f),
            size = Size(w * 0.66f, h * 0.57f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
        )

        // Visor / eyes
        drawRoundRect(
            color = eyeCutoutColor,
            topLeft = Offset(w * 0.25f, h * 0.39f),
            size = Size(w * 0.50f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
        )
        drawCircle(color = Color(0xFF38BDF8), radius = w * 0.065f, center = Offset(w * 0.37f, h * 0.50f))
        drawCircle(color = Color(0xFF38BDF8), radius = w * 0.065f, center = Offset(w * 0.63f, h * 0.50f))

        // Mouth grille
        drawLine(
            color = eyeCutoutColor,
            start = Offset(w * 0.34f, h * 0.72f),
            end = Offset(w * 0.66f, h * 0.72f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun PlayTriangleIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        path.rewind()
        path.moveTo(w * 0.26f, h * 0.18f)
        path.lineTo(w * 0.84f, h * 0.50f)
        path.lineTo(w * 0.26f, h * 0.82f)
        path.close()
        drawPath(path = path, color = tint)
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.10f, join = StrokeJoin.Round, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun SettingsGearIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val rOuter = w * 0.42f
        val rInner = w * 0.26f
        for (i in 0 until 8) {
            val angle = i * 45f
            rotate(degrees = angle, pivot = c) {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(c.x - w * 0.075f, c.y - rOuter),
                    size = Size(w * 0.15f, rOuter * 0.42f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                )
            }
        }
        drawCircle(
            color = tint,
            radius = rInner,
            center = c,
            style = Stroke(width = w * 0.15f),
        )
    }
}

@Composable
fun ReplayIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.12f).coerceAtLeast(2.2f)
        val inset = w * 0.18f
        drawArc(
            color = tint,
            startAngle = -55f,
            sweepAngle = 285f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2f, h - inset * 2f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        path.rewind()
        path.moveTo(w * 0.64f, h * 0.14f)
        path.lineTo(w * 0.85f, h * 0.26f)
        path.lineTo(w * 0.66f, h * 0.40f)
        path.close()
        drawPath(path = path, color = tint)
    }
}

@Composable
fun SlidersTuneIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.10f).coerceAtLeast(2f)
        val rows = listOf(0.26f to 0.34f, 0.50f to 0.68f, 0.74f to 0.44f)
        rows.forEach { (yFrac, knobFrac) ->
            val y = h * yFrac
            drawLine(
                color = tint,
                start = Offset(w * 0.14f, y),
                end = Offset(w * 0.86f, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * knobFrac, y))
        }
    }
}

@Composable
fun HomeHouseIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Roof
        path.rewind()
        path.moveTo(w * 0.12f, h * 0.48f)
        path.lineTo(w * 0.50f, h * 0.16f)
        path.lineTo(w * 0.88f, h * 0.48f)
        path.close()
        drawPath(path = path, color = tint)
        // House body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.22f, h * 0.44f),
            size = Size(w * 0.56f, h * 0.40f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        )
    }
}

@Composable
fun PauseBarsIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.22f
        val barH = h * 0.60f
        val top = h * 0.20f
        val r = CornerRadius(barW * 0.45f, barW * 0.45f)
        drawRoundRect(color = tint, topLeft = Offset(w * 0.22f, top), size = Size(barW, barH), cornerRadius = r)
        drawRoundRect(color = tint, topLeft = Offset(w * 0.56f, top), size = Size(barW, barH), cornerRadius = r)
    }
}

@Composable
fun SoundSpeakerIcon(
    muted: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.09f).coerceAtLeast(1.8f)

        // Speaker cone
        path.rewind()
        path.moveTo(w * 0.16f, h * 0.39f)
        path.lineTo(w * 0.33f, h * 0.39f)
        path.lineTo(w * 0.54f, h * 0.21f)
        path.lineTo(w * 0.54f, h * 0.79f)
        path.lineTo(w * 0.33f, h * 0.61f)
        path.lineTo(w * 0.16f, h * 0.61f)
        path.close()
        drawPath(path = path, color = tint)

        if (muted) {
            drawLine(
                color = tint,
                start = Offset(w * 0.65f, h * 0.36f),
                end = Offset(w * 0.87f, h * 0.64f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.87f, h * 0.36f),
                end = Offset(w * 0.65f, h * 0.64f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        } else {
            drawArc(
                color = tint,
                startAngle = -45f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(w * 0.50f, h * 0.33f),
                size = Size(w * 0.26f, h * 0.34f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = tint,
                startAngle = -52f,
                sweepAngle = 104f,
                useCenter = false,
                topLeft = Offset(w * 0.52f, h * 0.21f),
                size = Size(w * 0.38f, h * 0.58f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun BackArrowIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = (w * 0.12f).coerceAtLeast(2.2f)
        drawLine(
            color = tint,
            start = Offset(w * 0.78f, h * 0.50f),
            end = Offset(w * 0.24f, h * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        path.rewind()
        path.moveTo(w * 0.46f, h * 0.26f)
        path.lineTo(w * 0.22f, h * 0.50f)
        path.lineTo(w * 0.46f, h * 0.74f)
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun HumanAvatarIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(color = tint, radius = w * 0.21f, center = Offset(w * 0.50f, h * 0.32f))
        path.rewind()
        path.moveTo(w * 0.18f, h * 0.86f)
        path.quadraticTo(w * 0.50f, h * 0.48f, w * 0.82f, h * 0.86f)
        path.close()
        drawPath(path = path, color = tint)
    }
}

@Composable
fun CrownIcon(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    outlineColor: Color = Color(0xFF78350F),
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        path.rewind()
        path.moveTo(w * 0.12f, h * 0.76f)
        path.lineTo(w * 0.14f, h * 0.32f)
        path.lineTo(w * 0.36f, h * 0.54f)
        path.lineTo(w * 0.50f, h * 0.20f)
        path.lineTo(w * 0.64f, h * 0.54f)
        path.lineTo(w * 0.86f, h * 0.32f)
        path.lineTo(w * 0.88f, h * 0.76f)
        path.close()
        drawPath(path = path, color = color)
        drawPath(
            path = path,
            color = outlineColor,
            style = Stroke(width = (w * 0.08f).coerceAtLeast(1.3f), join = StrokeJoin.Round),
        )
        drawCircle(color = Color(0xFFFEF08A), radius = w * 0.07f, center = Offset(w * 0.50f, h * 0.20f))
    }
}

@Composable
fun EditPencilIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        path.rewind()
        path.moveTo(w * 0.18f, h * 0.82f)
        path.lineTo(w * 0.24f, h * 0.58f)
        path.lineTo(w * 0.68f, h * 0.14f)
        path.lineTo(w * 0.86f, h * 0.32f)
        path.lineTo(w * 0.42f, h * 0.76f)
        path.close()
        drawPath(path = path, color = tint)
    }
}

@Composable
fun MedalBadgeIcon(
    rank: Int,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    val (fill, rim, textCol) = when (rank) {
        1 -> Triple(Color(0xFFFBBF24), Color(0xFFB45309), Color(0xFF78350F))
        2 -> Triple(Color(0xFFE2E8F0), Color(0xFF64748B), Color(0xFF334155))
        3 -> Triple(Color(0xFFD97706), Color(0xFF78350F), Color(0xFF451A03))
        else -> Triple(Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF334155))
    }
    val ribbonPath = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Top ribbon tails
        ribbonPath.rewind()
        ribbonPath.moveTo(w * 0.28f, h * 0.08f)
        ribbonPath.lineTo(w * 0.44f, h * 0.42f)
        ribbonPath.lineTo(w * 0.24f, h * 0.42f)
        ribbonPath.close()
        drawPath(path = ribbonPath, color = Color(0xFFDC2626))

        ribbonPath.rewind()
        ribbonPath.moveTo(w * 0.72f, h * 0.08f)
        ribbonPath.lineTo(w * 0.76f, h * 0.42f)
        ribbonPath.lineTo(w * 0.56f, h * 0.42f)
        ribbonPath.close()
        drawPath(path = ribbonPath, color = Color(0xFF2563EB))

        val c = Offset(w * 0.50f, h * 0.62f)
        val r = w * 0.33f
        drawCircle(color = fill, radius = r, center = c)
        drawCircle(color = Color.White.copy(alpha = 0.45f), radius = r * 0.76f, center = c, style = Stroke(width = 1.6f))
        drawCircle(color = rim, radius = r, center = c, style = Stroke(width = 2.0f))

        // Inner star on medal #1 or inner dot on #2/#3
        if (rank == 1) {
            ribbonPath.rewind()
            val sr = r * 0.52f
            val ir = sr * 0.45f
            for (i in 0 until 10) {
                val rad = if (i % 2 == 0) sr else ir
                val a = -PI / 2.0 + i * (PI / 5.0)
                val px = c.x + (cos(a) * rad).toFloat()
                val py = c.y + (sin(a) * rad).toFloat()
                if (i == 0) ribbonPath.moveTo(px, py) else ribbonPath.lineTo(px, py)
            }
            ribbonPath.close()
            drawPath(path = ribbonPath, color = textCol)
        } else {
            drawCircle(color = textCol.copy(alpha = 0.7f), radius = r * 0.28f, center = c)
        }
    }
}

@Composable
fun StatTurnsIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val stroke = (w * 0.12f).coerceAtLeast(1.8f)
        drawCircle(color = tint, radius = w * 0.38f, center = c, style = Stroke(width = stroke))
        drawLine(color = tint, start = c, end = Offset(c.x, h * 0.26f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color = tint, start = c, end = Offset(w * 0.68f, c.y), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
fun StatCaptureIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        path.rewind()
        for (i in 0 until 12) {
            val rad = if (i % 2 == 0) w * 0.44f else w * 0.22f
            val a = -PI / 2.0 + i * (PI / 6.0)
            val px = c.x + (cos(a) * rad).toFloat()
            val py = c.y + (sin(a) * rad).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        drawPath(path = path, color = tint)
    }
}

/**
 * Vector hero crest for the Home screen: angled mini Ludo board + 3D die + 4 standing 2.5D pawns.
 */
@Composable
fun HomeHeroCrest(
    modifier: Modifier = Modifier,
    width: Dp = 240.dp,
    height: Dp = 118.dp,
) {
    val bodyPath = remember { Path() }
    val shadePath = remember { Path() }
    val markerPath = remember { Path() }
    val diePath = remember { Path() }
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val w = this.size.width
        val h = this.size.height

        // Angled mini Ludo board pedestal in the center-back
        val cx = w * 0.50f
        val cy = h * 0.66f
        val bw = w * 0.56f
        val bh = h * 0.44f

        // Drop shadow
        diePath.rewind()
        diePath.moveTo(cx, cy - bh * 0.45f + 6f)
        diePath.lineTo(cx + bw * 0.52f, cy + 6f)
        diePath.lineTo(cx, cy + bh * 0.52f + 6f)
        diePath.lineTo(cx - bw * 0.52f, cy + 6f)
        diePath.close()
        drawPath(path = diePath, color = Color.Black.copy(alpha = 0.28f))

        // Board thickness edge
        diePath.rewind()
        diePath.moveTo(cx - bw * 0.52f, cy)
        diePath.lineTo(cx, cy + bh * 0.52f)
        diePath.lineTo(cx + bw * 0.52f, cy)
        diePath.lineTo(cx + bw * 0.52f, cy + 9f)
        diePath.lineTo(cx, cy + bh * 0.52f + 9f)
        diePath.lineTo(cx - bw * 0.52f, cy + 9f)
        diePath.close()
        drawPath(path = diePath, color = Color(0xFF94A3B8))

        // Top diamond mini board
        diePath.rewind()
        diePath.moveTo(cx, cy - bh * 0.45f)
        diePath.lineTo(cx + bw * 0.52f, cy)
        diePath.lineTo(cx, cy + bh * 0.52f)
        diePath.lineTo(cx - bw * 0.52f, cy)
        diePath.close()
        drawPath(path = diePath, color = Color(0xFFFFFBEB))
        drawPath(path = diePath, color = Color(0xFF1E293B), style = Stroke(width = 2.4f, join = StrokeJoin.Round))

        // 4 colored quadrant diamonds on the mini board
        val qScale = 0.40f
        val quads = listOf(
            LudoColor.GREEN.fillColor to Offset(0f, -bh * 0.24f),
            LudoColor.YELLOW.fillColor to Offset(bw * 0.24f, 0f),
            LudoColor.RED.fillColor to Offset(-bw * 0.24f, 0f),
            LudoColor.BLUE.fillColor to Offset(0f, bh * 0.24f),
        )
        quads.forEach { (col, off) ->
            val qx = cx + off.x
            val qy = cy + off.y
            diePath.rewind()
            diePath.moveTo(qx, qy - bh * 0.45f * qScale)
            diePath.lineTo(qx + bw * 0.52f * qScale, qy)
            diePath.lineTo(qx, qy + bh * 0.52f * qScale)
            diePath.lineTo(qx - bw * 0.52f * qScale, qy)
            diePath.close()
            drawPath(path = diePath, color = col)
        }

        // Angled mini 3D die sitting at right-front
        val dieSize = w * 0.125f
        val dieTopLeft = Offset(cx + bw * 0.36f, cy - dieSize * 0.35f)
        rotate(degrees = 14f, pivot = dieTopLeft + Offset(dieSize / 2f, dieSize / 2f)) {
            drawRoundRect(
                color = Color(0xFFCBD5E1),
                topLeft = Offset(dieTopLeft.x, dieTopLeft.y + 4f),
                size = Size(dieSize, dieSize),
                cornerRadius = CornerRadius(dieSize * 0.22f, dieSize * 0.22f),
            )
            drawRoundRect(
                color = Color.White,
                topLeft = dieTopLeft,
                size = Size(dieSize, dieSize),
                cornerRadius = CornerRadius(dieSize * 0.22f, dieSize * 0.22f),
            )
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = dieTopLeft,
                size = Size(dieSize, dieSize),
                cornerRadius = CornerRadius(dieSize * 0.22f, dieSize * 0.22f),
                style = Stroke(width = 2.0f),
            )
            val pipR = dieSize * 0.11f
            listOf(
                Offset(0.28f, 0.28f),
                Offset(0.72f, 0.28f),
                Offset(0.50f, 0.50f),
                Offset(0.28f, 0.72f),
                Offset(0.72f, 0.72f),
            ).forEach { (px, py) ->
                drawCircle(
                    color = Color(0xFF111827),
                    radius = pipR,
                    center = Offset(dieTopLeft.x + dieSize * px, dieTopLeft.y + dieSize * py),
                )
            }
        }

        // 4 colorful standing 2.5D pawns arranged in front
        val pawnPositions = listOf(
            LudoColor.RED to Offset(w * 0.24f, h * 0.48f),
            LudoColor.GREEN to Offset(w * 0.41f, h * 0.40f),
            LudoColor.YELLOW to Offset(w * 0.59f, h * 0.40f),
            LudoColor.BLUE to Offset(w * 0.76f, h * 0.48f),
        )
        val pawnR = w * 0.088f
        pawnPositions.forEach { (ludoColor, pos) ->
            drawStandingPawn(
                center = pos,
                radius = pawnR,
                color = ludoColor,
                outlineColor = Color(0xFF14181F),
                rimColor = Color.White,
                shadowColor = Color(0x50000000),
                bodyPath = bodyPath,
                markerPath = markerPath,
                headPath = shadePath,
            )
        }
    }
}

/**
 * Celebratory vector crest for the Results screen: golden laurel + trophy aura + crown over the winner's pawn.
 */
@Composable
fun VictoryWinnerCrest(
    winnerColor: LudoColor,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
) {
    val bodyPath = remember { Path() }
    val shadePath = remember { Path() }
    val markerPath = remember { Path() }
    val crownPath = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w * 0.50f, h * 0.54f)

        // Warm golden aura rings
        drawCircle(color = Color(0xFFFDE68A).copy(alpha = 0.55f), radius = w * 0.46f, center = c)
        drawCircle(color = Color(0xFFFBBF24).copy(alpha = 0.35f), radius = w * 0.36f, center = c)

        // Left & right golden laurel arcs
        val laurelColor = Color(0xFFD97706)
        for (i in 0 until 5) {
            val angleDeg = 135f + i * 20f
            val rad = angleDeg * (PI / 180.0)
            val lx = c.x + (cos(rad) * w * 0.37f).toFloat()
            val ly = c.y + (sin(rad) * w * 0.37f).toFloat()
            drawOval(
                color = laurelColor,
                topLeft = Offset(lx - w * 0.055f, ly - w * 0.032f),
                size = Size(w * 0.11f, w * 0.064f),
            )
            val rx = c.x - (cos(rad) * w * 0.37f).toFloat()
            drawOval(
                color = laurelColor,
                topLeft = Offset(rx - w * 0.055f, ly - w * 0.032f),
                size = Size(w * 0.11f, w * 0.064f),
            )
        }

        // Standing 2.5D winner pawn
        drawStandingPawn(
            center = Offset(c.x, h * 0.62f),
            radius = w * 0.22f,
            color = winnerColor,
            outlineColor = Color(0xFF14181F),
            rimColor = Color.White,
            shadowColor = Color(0x52000000),
            bodyPath = bodyPath,
            markerPath = markerPath,
            headPath = shadePath,
        )

        // Golden crown perched cleanly above the pawn head
        val cw = w * 0.34f
        val ch = h * 0.22f
        val ct = h * 0.12f
        val cl = c.x - cw / 2f
        crownPath.rewind()
        crownPath.moveTo(cl + cw * 0.08f, ct + ch)
        crownPath.lineTo(cl, ct + ch * 0.24f)
        crownPath.lineTo(cl + cw * 0.30f, ct + ch * 0.60f)
        crownPath.lineTo(cl + cw * 0.50f, ct)
        crownPath.lineTo(cl + cw * 0.70f, ct + ch * 0.60f)
        crownPath.lineTo(cl + cw, ct + ch * 0.24f)
        crownPath.lineTo(cl + cw * 0.92f, ct + ch)
        crownPath.close()
        drawPath(path = crownPath, color = Color(0xFFFBBF24))
        drawPath(
            path = crownPath,
            color = Color(0xFF78350F),
            style = Stroke(width = 2.2f, join = StrokeJoin.Round),
        )
        drawCircle(color = Color(0xFFFEF08A), radius = w * 0.025f, center = Offset(c.x, ct))
    }
}

/**
 * Pure-vector reaction badge icon (no system emoji) for in-yard player reaction popups.
 */
@Composable
fun VectorReactionIcon(
    reaction: PlayerReaction,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w * 0.50f, h * 0.50f)

        when (reaction) {
            PlayerReaction.CAPTURED_VICTIM -> {
                // Dizzy/shocked vector badge: coral circle, spiral/X eyes, wavy mouth, lightning bolt
                drawCircle(color = Color(0xFFDC2626), radius = w * 0.45f, center = c)
                drawCircle(
                    color = Color(0xFF7F1D1D),
                    radius = w * 0.45f,
                    center = c,
                    style = Stroke(width = 1.8f),
                )
                // Crossed dizzy eyes
                val eyeY = h * 0.42f
                val eyeSpan = w * 0.14f
                val d = w * 0.07f
                listOf(w * 0.5f - eyeSpan, w * 0.5f + eyeSpan).forEach { ex ->
                    drawLine(
                        color = Color.White,
                        start = Offset(ex - d, eyeY - d),
                        end = Offset(ex + d, eyeY + d),
                        strokeWidth = 2.0f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(ex + d, eyeY - d),
                        end = Offset(ex - d, eyeY + d),
                        strokeWidth = 2.0f,
                        cap = StrokeCap.Round,
                    )
                }
                // Shocked O mouth
                drawCircle(
                    color = Color.White,
                    radius = w * 0.11f,
                    center = Offset(c.x, h * 0.68f),
                    style = Stroke(width = 2.0f),
                )
                // Mini yellow lightning spark top-right
                path.rewind()
                path.moveTo(w * 0.78f, h * 0.08f)
                path.lineTo(w * 0.66f, h * 0.28f)
                path.lineTo(w * 0.78f, h * 0.28f)
                path.lineTo(w * 0.68f, h * 0.46f)
                drawPath(
                    path = path,
                    color = Color(0xFFFDE047),
                    style = Stroke(width = 2.0f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            PlayerReaction.CAPTURED_ATTACKER -> {
                // Smug/star burst vector badge: vibrant sunburst + cool star gleam
                path.rewind()
                for (i in 0 until 12) {
                    val rad = if (i % 2 == 0) w * 0.47f else w * 0.30f
                    val a = -PI / 2.0 + i * (PI / 6.0)
                    val px = c.x + (cos(a) * rad).toFloat()
                    val py = c.y + (sin(a) * rad).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path = path, color = Color(0xFFF59E0B))
                drawPath(
                    path = path,
                    color = Color(0xFF78350F),
                    style = Stroke(width = 1.6f, join = StrokeJoin.Round),
                )
                // Confident grin arc + cool visor eyes
                drawRoundRect(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(w * 0.26f, h * 0.36f),
                    size = Size(w * 0.21f, h * 0.13f),
                    cornerRadius = CornerRadius(3f, 3f),
                )
                drawRoundRect(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(w * 0.53f, h * 0.36f),
                    size = Size(w * 0.21f, h * 0.13f),
                    cornerRadius = CornerRadius(3f, 3f),
                )
                drawArc(
                    color = Color(0xFF1E293B),
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(w * 0.32f, h * 0.45f),
                    size = Size(w * 0.36f, h * 0.26f),
                    style = Stroke(width = 2.0f, cap = StrokeCap.Round),
                )
            }

            PlayerReaction.PAWN_HOME -> {
                // Crown / celebration badge on emerald glow
                drawCircle(color = Color(0xFF10B981), radius = w * 0.45f, center = c)
                drawCircle(
                    color = Color(0xFF064E3B),
                    radius = w * 0.45f,
                    center = c,
                    style = Stroke(width = 1.6f),
                )
                path.rewind()
                path.moveTo(w * 0.22f, h * 0.68f)
                path.lineTo(w * 0.24f, h * 0.34f)
                path.lineTo(w * 0.39f, h * 0.50f)
                path.lineTo(w * 0.50f, h * 0.24f)
                path.lineTo(w * 0.61f, h * 0.50f)
                path.lineTo(w * 0.76f, h * 0.34f)
                path.lineTo(w * 0.78f, h * 0.68f)
                path.close()
                drawPath(path = path, color = Color(0xFFFDE047))
                drawPath(
                    path = path,
                    color = Color(0xFF78350F),
                    style = Stroke(width = 1.4f, join = StrokeJoin.Round),
                )
            }

            PlayerReaction.ROLLED_SIX -> {
                // Sparkle/flame bonus vector badge: bright flame + 4-point star sparkles
                path.rewind()
                path.moveTo(w * 0.50f, h * 0.10f)
                path.quadraticTo(w * 0.84f, h * 0.38f, w * 0.74f, h * 0.72f)
                path.quadraticTo(w * 0.64f, h * 0.88f, w * 0.50f, h * 0.88f)
                path.quadraticTo(w * 0.36f, h * 0.88f, w * 0.26f, h * 0.72f)
                path.quadraticTo(w * 0.16f, h * 0.38f, w * 0.50f, h * 0.10f)
                path.close()
                drawPath(path = path, color = Color(0xFFF97316))
                drawPath(
                    path = path,
                    color = Color(0xFF7C2D12),
                    style = Stroke(width = 1.6f, join = StrokeJoin.Round),
                )
                // Inner golden star core
                path.rewind()
                val sc = Offset(w * 0.50f, h * 0.58f)
                val sr = w * 0.22f
                val sir = w * 0.09f
                for (i in 0 until 8) {
                    val rad = if (i % 2 == 0) sr else sir
                    val a = -PI / 2.0 + i * (PI / 4.0)
                    val px = sc.x + (cos(a) * rad).toFloat()
                    val py = sc.y + (sin(a) * rad).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path = path, color = Color(0xFFFEF08A))
            }
        }
    }
}
