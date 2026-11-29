package ludo.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import ludo.app.model.AvatarStyle
import ludo.app.model.LudoColor
import ludo.app.ui.board.drawStandingPawn

@Composable
fun PassAndPlayIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
) {
    val bodyPath = remember { Path() }
    val shadePath = remember { Path() }
    val markerPath = remember { Path() }
    val sparkPath = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.25f

        // Two glossy standing Ludo pawns side-by-side (red-orange and emerald)
        drawStandingPawn(
            center = Offset(w * 0.30f, h * 0.58f),
            radius = r,
            color = LudoColor.RED,
            outlineColor = Color(0xFF14181F),
            rimColor = Color.White,
            shadowColor = Color(0x45000000),
            bodyPath = bodyPath,
            markerPath = markerPath,
            headPath = shadePath,
        )
        drawStandingPawn(
            center = Offset(w * 0.70f, h * 0.58f),
            radius = r,
            color = LudoColor.GREEN,
            outlineColor = Color(0xFF14181F),
            rimColor = Color.White,
            shadowColor = Color(0x45000000),
            bodyPath = bodyPath,
            markerPath = markerPath,
            headPath = shadePath,
        )

        // Crisp golden 4-point spark between them
        val sc = Offset(w * 0.50f, h * 0.26f)
        val sr = w * 0.16f
        val sir = sr * 0.36f
        sparkPath.rewind()
        for (i in 0 until 8) {
            val rad = if (i % 2 == 0) sr else sir
            val a = -PI / 2.0 + i * (PI / 4.0)
            val px = sc.x + (cos(a) * rad).toFloat()
            val py = sc.y + (sin(a) * rad).toFloat()
            if (i == 0) sparkPath.moveTo(px, py) else sparkPath.lineTo(px, py)
        }
        sparkPath.close()
        drawPath(path = sparkPath, color = Color(0xFFFDE047))
        drawPath(
            path = sparkPath,
            color = Color(0xFF14181F),
            style = Stroke(width = (w * 0.055f).coerceAtLeast(1.4f), join = StrokeJoin.Round),
        )
    }
}

@Composable
fun BotRobotIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    eyeCutoutColor: Color = Color(0xFF0F172A),
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val outline = Color(0xFF14181F)
        val stroke = (w * 0.08f).coerceAtLeast(2.0f)

        // Antenna stalk + bright red tip
        drawLine(
            color = outline,
            start = Offset(w * 0.50f, h * 0.15f),
            end = Offset(w * 0.50f, h * 0.30f),
            strokeWidth = stroke * 1.4f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color(0xFFCBD5E1),
            start = Offset(w * 0.50f, h * 0.15f),
            end = Offset(w * 0.50f, h * 0.30f),
            strokeWidth = stroke * 0.7f,
            cap = StrokeCap.Round,
        )
        drawCircle(color = Color(0xFFEF4444), radius = w * 0.095f, center = Offset(w * 0.50f, h * 0.13f))
        drawCircle(
            color = outline,
            radius = w * 0.095f,
            center = Offset(w * 0.50f, h * 0.13f),
            style = Stroke(width = stroke * 0.85f),
        )
        drawCircle(color = Color.White.copy(alpha = 0.6f), radius = w * 0.03f, center = Offset(w * 0.47f, h * 0.10f))

        // Side ear pods
        listOf(w * 0.06f, w * 0.82f).forEach { earX ->
            drawRoundRect(
                color = Color(0xFFF59E0B),
                topLeft = Offset(earX, h * 0.44f),
                size = Size(w * 0.12f, h * 0.25f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            )
            drawRoundRect(
                color = outline,
                topLeft = Offset(earX, h * 0.44f),
                size = Size(w * 0.12f, h * 0.25f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = Stroke(width = stroke * 0.85f),
            )
        }

        // Shaded retro-cute rounded casing
        val headRectTop = Offset(w * 0.16f, h * 0.27f)
        val headSize = Size(w * 0.68f, h * 0.58f)
        val headCorner = CornerRadius(w * 0.18f, w * 0.18f)
        drawRoundRect(color = Color(0xFF94A3B8), topLeft = Offset(headRectTop.x, headRectTop.y + h * 0.04f), size = headSize, cornerRadius = headCorner)
        drawRoundRect(color = Color(0xFFF8FAFC), topLeft = headRectTop, size = headSize, cornerRadius = headCorner)
        // Upper gloss highlight strip
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.21f, h * 0.30f),
            size = Size(w * 0.58f, h * 0.10f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        )
        drawRoundRect(color = outline, topLeft = headRectTop, size = headSize, cornerRadius = headCorner, style = Stroke(width = stroke))

        // Dark visor + glowing cyan eyes
        drawRoundRect(
            color = Color(0xFF0F172A),
            topLeft = Offset(w * 0.24f, h * 0.39f),
            size = Size(w * 0.52f, h * 0.24f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
        )
        listOf(w * 0.37f, w * 0.63f).forEach { ex ->
            drawCircle(color = Color(0xFF0EA5E9).copy(alpha = 0.45f), radius = w * 0.105f, center = Offset(ex, h * 0.51f))
            drawCircle(color = Color(0xFF38BDF8), radius = w * 0.072f, center = Offset(ex, h * 0.51f))
            drawCircle(color = Color.White, radius = w * 0.028f, center = Offset(ex - w * 0.02f, h * 0.49f))
        }

        // Cute smile / vent line
        drawLine(
            color = Color(0xFF334155),
            start = Offset(w * 0.35f, h * 0.72f),
            end = Offset(w * 0.65f, h * 0.72f),
            strokeWidth = stroke * 0.85f,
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
    // Bold crossed stylized swords with thick dark outline & golden crossguards
    val path = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val outline = Color(0xFF14181F)
        val stroke = (w * 0.09f).coerceAtLeast(1.8f)

        listOf(-45f, 45f).forEach { deg ->
            rotate(degrees = deg, pivot = c) {
                // Blade
                path.rewind()
                path.moveTo(c.x, h * 0.10f)
                path.lineTo(c.x + w * 0.085f, h * 0.25f)
                path.lineTo(c.x + w * 0.07f, h * 0.68f)
                path.lineTo(c.x - w * 0.07f, h * 0.68f)
                path.lineTo(c.x - w * 0.085f, h * 0.25f)
                path.close()
                drawPath(path = path, color = Color(0xFFE2E8F0))
                drawPath(path = path, color = outline, style = Stroke(width = stroke, join = StrokeJoin.Round))
                // Crossguard
                drawRoundRect(
                    color = Color(0xFFF59E0B),
                    topLeft = Offset(c.x - w * 0.19f, h * 0.65f),
                    size = Size(w * 0.38f, h * 0.09f),
                    cornerRadius = CornerRadius(3f, 3f),
                )
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(c.x - w * 0.19f, h * 0.65f),
                    size = Size(w * 0.38f, h * 0.09f),
                    cornerRadius = CornerRadius(3f, 3f),
                    style = Stroke(width = stroke * 0.85f),
                )
                // Grip & pommel
                drawLine(
                    color = outline,
                    start = Offset(c.x, h * 0.74f),
                    end = Offset(c.x, h * 0.88f),
                    strokeWidth = stroke * 1.4f,
                    cap = StrokeCap.Round,
                )
                drawCircle(color = Color(0xFFFBBF24), radius = w * 0.065f, center = Offset(c.x, h * 0.89f))
                drawCircle(
                    color = outline,
                    radius = w * 0.065f,
                    center = Offset(c.x, h * 0.89f),
                    style = Stroke(width = stroke * 0.7f),
                )
            }
        }
        // Central clash spark
        drawCircle(color = Color(0xFFFDE047), radius = w * 0.09f, center = Offset(c.x, h * 0.44f))
    }
}

/**
 * Vector hero crest for the Home screen: angled mini Ludo board + live floating 3D die + 4 standing 2.5D pawns.
 */
@Composable
fun HomeHeroCrest(
    modifier: Modifier = Modifier,
    width: Dp = 240.dp,
    height: Dp = 118.dp,
    reduceMotion: Boolean = false,
) {
    val bodyPath = remember { Path() }
    val shadePath = remember { Path() }
    val markerPath = remember { Path() }
    val diePath = remember { Path() }
    val floatPhase: State<Float> = if (!reduceMotion) {
        val transition = rememberInfiniteTransition(label = "home_hero_float")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "float_phase",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    Canvas(modifier = modifier.size(width = width, height = height)) {
        val w = this.size.width
        val h = this.size.height
        val phase = if (reduceMotion) 0f else floatPhase.value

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

        // Angled mini 3D die floating gently in the draw phase
        val dieBob = if (reduceMotion) 0f else sin(phase + 1.1f) * 3.dp.toPx()
        val dieSize = w * 0.125f
        val dieTopLeft = Offset(cx + bw * 0.36f, cy - dieSize * 0.35f + dieBob)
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

        // 4 colorful standing 2.5D pawns with slow draw-phase staggered float
        val pawnPositions = listOf(
            LudoColor.RED to Offset(w * 0.24f, h * 0.48f),
            LudoColor.GREEN to Offset(w * 0.41f, h * 0.40f),
            LudoColor.YELLOW to Offset(w * 0.59f, h * 0.40f),
            LudoColor.BLUE to Offset(w * 0.76f, h * 0.48f),
        )
        val pawnR = w * 0.088f
        pawnPositions.forEachIndexed { idx, (ludoColor, pos) ->
            val bob = if (reduceMotion) 0f else sin(phase + idx * 0.9f) * 2.8.dp.toPx()
            drawStandingPawn(
                center = Offset(pos.x, pos.y + bob),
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
 * Celebratory vector crest for the Results screen: gleaming golden trophy cup with curved handles,
 * star emblem, and laurel wreath framing the winner's standing pawn and crown.
 */
@Composable
fun VictoryWinnerCrest(
    winnerColor: LudoColor,
    modifier: Modifier = Modifier,
    size: Dp = 116.dp,
) {
    val bodyPath = remember { Path() }
    val shadePath = remember { Path() }
    val markerPath = remember { Path() }
    val crownPath = remember { Path() }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w * 0.50f, h * 0.54f)
        val outline = Color(0xFF14181F)
        val strokeW = (w * 0.022f).coerceAtLeast(2.2f)

        // Warm golden aura rings
        drawCircle(color = Color(0xFFFDE68A).copy(alpha = 0.58f), radius = w * 0.47f, center = c)
        drawCircle(color = Color(0xFFFBBF24).copy(alpha = 0.34f), radius = w * 0.38f, center = c)

        // Left & right golden laurel wreath
        val laurelColor = Color(0xFFD97706)
        for (i in 0 until 5) {
            val angleDeg = 128f + i * 21f
            val rad = angleDeg * (PI / 180.0)
            val lx = c.x + (cos(rad) * w * 0.40f).toFloat()
            val ly = c.y + (sin(rad) * w * 0.40f).toFloat()
            drawOval(
                color = laurelColor,
                topLeft = Offset(lx - w * 0.052f, ly - w * 0.030f),
                size = Size(w * 0.104f, w * 0.060f),
            )
            val rx = c.x - (cos(rad) * w * 0.40f).toFloat()
            drawOval(
                color = laurelColor,
                topLeft = Offset(rx - w * 0.052f, ly - w * 0.030f),
                size = Size(w * 0.104f, w * 0.060f),
            )
        }

        // Gleaming golden trophy cup behind/framing the winner pawn
        val cupTop = h * 0.28f
        val cupBot = h * 0.72f
        val cupMidX = w * 0.50f
        // Curved trophy handles (left & right)
        drawArc(
            color = Color(0xFFF59E0B),
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.34f),
            size = Size(w * 0.22f, h * 0.26f),
            style = Stroke(width = w * 0.055f, cap = StrokeCap.Round),
        )
        drawArc(
            color = outline,
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.34f),
            size = Size(w * 0.22f, h * 0.26f),
            style = Stroke(width = strokeW * 0.9f, cap = StrokeCap.Round),
        )
        drawArc(
            color = Color(0xFFF59E0B),
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.64f, h * 0.34f),
            size = Size(w * 0.22f, h * 0.26f),
            style = Stroke(width = w * 0.055f, cap = StrokeCap.Round),
        )
        drawArc(
            color = outline,
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.64f, h * 0.34f),
            size = Size(w * 0.22f, h * 0.26f),
            style = Stroke(width = strokeW * 0.9f, cap = StrokeCap.Round),
        )

        // Trophy cup bowl
        crownPath.rewind()
        crownPath.moveTo(w * 0.26f, cupTop)
        crownPath.lineTo(w * 0.74f, cupTop)
        crownPath.quadraticTo(w * 0.72f, cupBot * 0.92f, cupMidX, cupBot)
        crownPath.quadraticTo(w * 0.28f, cupBot * 0.92f, w * 0.26f, cupTop)
        crownPath.close()
        drawPath(path = crownPath, color = Color(0xFFFBBF24))
        drawPath(path = crownPath, color = outline, style = Stroke(width = strokeW, join = StrokeJoin.Round))

        // Trophy pedestal & base
        drawRect(color = Color(0xFFD97706), topLeft = Offset(w * 0.44f, cupBot), size = Size(w * 0.12f, h * 0.12f))
        drawRoundRect(
            color = Color(0xFFB45309),
            topLeft = Offset(w * 0.32f, h * 0.83f),
            size = Size(w * 0.36f, h * 0.09f),
            cornerRadius = CornerRadius(6f, 6f),
        )
        drawRoundRect(
            color = outline,
            topLeft = Offset(w * 0.32f, h * 0.83f),
            size = Size(w * 0.36f, h * 0.09f),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = strokeW),
        )

        // Standing 2.5D winner pawn centered inside the trophy crest
        drawStandingPawn(
            center = Offset(c.x, h * 0.62f),
            radius = w * 0.19f,
            color = winnerColor,
            outlineColor = outline,
            rimColor = Color.White,
            shadowColor = Color(0x52000000),
            bodyPath = bodyPath,
            markerPath = markerPath,
            headPath = shadePath,
        )

        // Golden crown perched cleanly above the winner's pawn head
        val cw = w * 0.32f
        val ch = h * 0.19f
        val ct = h * 0.08f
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
        drawPath(path = crownPath, color = Color(0xFFFDE047))
        drawPath(
            path = crownPath,
            color = outline,
            style = Stroke(width = strokeW, join = StrokeJoin.Round),
        )
        drawCircle(color = Color.White, radius = w * 0.025f, center = Offset(c.x, ct + ch * 0.15f))
    }
}

/**
 * Framed circular 2.5D vector avatar medallion supporting both [AvatarStyle.MASCOTS]
 * (Fox, Frog, Lion, Penguin) and [AvatarStyle.PORTRAITS] (4 distinct color-coordinated
 * stylized human characters), with an optional top-right golden leader crown.
 */
@Composable
fun PlayerAvatarMedallion(
    color: LudoColor,
    avatarStyle: AvatarStyle,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    showLeaderCrown: Boolean = false,
) {
    val clipCirclePath = remember { Path() }
    val workPath = remember { Path() }
    val auxPath = remember { Path() }

    Box(modifier = modifier.size(size)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val c = Offset(w * 0.50f, h * 0.50f)
            val radius = (this.size.minDimension * 0.46f).coerceAtLeast(4f)
            val outline = Color(0xFF14181F)
            val strokeW = (w * 0.055f).coerceAtLeast(1.3f)

            // 2.5D subtle drop shadow
            drawCircle(
                color = Color.Black.copy(alpha = 0.22f),
                radius = radius,
                center = Offset(c.x, c.y + (h * 0.05f).coerceAtLeast(1.2f)),
            )

            // Medallion base disc
            drawCircle(color = color.tintColor, radius = radius, center = c)

            // Clipped character portrait inside the circular frame
            clipCirclePath.rewind()
            clipCirclePath.addOval(
                Rect(
                    left = c.x - radius * 0.92f,
                    top = c.y - radius * 0.92f,
                    right = c.x + radius * 0.92f,
                    bottom = c.y + radius * 0.92f,
                ),
            )
            clipPath(clipCirclePath) {
                when (avatarStyle) {
                    AvatarStyle.MASCOTS -> drawMascotAvatar(
                        color = color,
                        c = c,
                        r = radius,
                        outline = outline,
                        workPath = workPath,
                        auxPath = auxPath,
                    )
                    AvatarStyle.PORTRAITS -> drawHumanPortraitAvatar(
                        color = color,
                        c = c,
                        r = radius,
                        outline = outline,
                        workPath = workPath,
                        auxPath = auxPath,
                    )
                }
            }

            // Inner top-left specular rim highlight + colored ring + crisp dark outline
            drawArc(
                color = Color.White.copy(alpha = 0.72f),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(c.x - radius * 0.84f, c.y - radius * 0.84f),
                size = Size(radius * 1.68f, radius * 1.68f),
                style = Stroke(width = (w * 0.045f).coerceAtLeast(1.0f), cap = StrokeCap.Round),
            )
            drawCircle(
                color = color.fillColor,
                radius = radius * 0.94f,
                center = c,
                style = Stroke(width = (w * 0.085f).coerceAtLeast(1.8f)),
            )
            drawCircle(
                color = outline,
                radius = radius,
                center = c,
                style = Stroke(width = strokeW),
            )
        }

        if (showLeaderCrown) {
            val crownSize = (size * 0.56f).coerceAtLeast(13.dp)
            CrownIcon(
                color = Color(0xFFFBBF24),
                outlineColor = Color(0xFF78350F),
                size = crownSize,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-4).dp),
            )
        }
    }
}

private fun DrawScope.drawMascotAvatar(
    color: LudoColor,
    c: Offset,
    r: Float,
    outline: Color,
    workPath: Path,
    auxPath: Path,
) {
    val stroke = (r * 0.085f).coerceAtLeast(1.0f)
    when (color) {
        LudoColor.RED -> {
            // Fox (Red): warm terracotta-orange fur, pointed ears, cream cheeks, dark nose
            val fur = Color(0xFFEA580C)
            val furDark = Color(0xFF9A3412)
            // Collar
            drawCircle(color = color.fillColor, radius = r * 0.72f, center = Offset(c.x, c.y + r * 0.92f))
            // Pointed ears
            listOf(-1f, 1f).forEach { dir ->
                workPath.rewind()
                workPath.moveTo(c.x + dir * r * 0.14f, c.y - r * 0.24f)
                workPath.lineTo(c.x + dir * r * 0.56f, c.y - r * 0.74f)
                workPath.lineTo(c.x + dir * r * 0.60f, c.y - r * 0.08f)
                workPath.close()
                drawPath(path = workPath, color = fur)
                drawPath(path = workPath, color = outline, style = Stroke(width = stroke, join = StrokeJoin.Round))

                auxPath.rewind()
                auxPath.moveTo(c.x + dir * r * 0.26f, c.y - r * 0.24f)
                auxPath.lineTo(c.x + dir * r * 0.49f, c.y - r * 0.56f)
                auxPath.lineTo(c.x + dir * r * 0.50f, c.y - r * 0.16f)
                auxPath.close()
                drawPath(path = auxPath, color = Color(0xFFFFEDD5))
            }
            // Head
            drawOval(
                color = fur,
                topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.44f),
                size = Size(r * 1.24f, r * 1.02f),
            )
            // Cream cheek mask
            listOf(-1f, 1f).forEach { dir ->
                drawOval(
                    color = Color(0xFFFFF7ED),
                    topLeft = Offset(c.x + dir * r * 0.28f - r * 0.28f, c.y + r * 0.02f),
                    size = Size(r * 0.56f, r * 0.46f),
                )
            }
            drawOval(
                color = outline,
                topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.44f),
                size = Size(r * 1.24f, r * 1.02f),
                style = Stroke(width = stroke),
            )
            // Eyes + catchlights
            listOf(-1f, 1f).forEach { dir ->
                val ex = c.x + dir * r * 0.24f
                val ey = c.y - r * 0.04f
                drawCircle(color = outline, radius = r * 0.095f, center = Offset(ex, ey))
                drawCircle(color = Color.White, radius = r * 0.036f, center = Offset(ex - r * 0.025f, ey - r * 0.03f))
            }
            // Nose + cute smile
            workPath.rewind()
            workPath.moveTo(c.x - r * 0.11f, c.y + r * 0.16f)
            workPath.lineTo(c.x + r * 0.11f, c.y + r * 0.16f)
            workPath.lineTo(c.x, c.y + r * 0.30f)
            workPath.close()
            drawPath(path = workPath, color = furDark)
            drawArc(
                color = outline,
                startAngle = 15f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.16f, c.y + r * 0.24f),
                size = Size(r * 0.32f, r * 0.18f),
                style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round),
            )
        }

        LudoColor.GREEN -> {
            // Frog (Green): bright emerald head, raised top eyes, rosy cheeks, wide happy grin
            val frogBody = Color(0xFF10B981)
            val frogBelly = Color(0xFFD1FAE5)
            // Collar / shoulders
            drawCircle(color = color.fillColor, radius = r * 0.72f, center = Offset(c.x, c.y + r * 0.94f))
            // Raised eye domes
            listOf(-1f, 1f).forEach { dir ->
                drawCircle(
                    color = frogBody,
                    radius = r * 0.25f,
                    center = Offset(c.x + dir * r * 0.32f, c.y - r * 0.34f),
                )
                drawCircle(
                    color = outline,
                    radius = r * 0.25f,
                    center = Offset(c.x + dir * r * 0.32f, c.y - r * 0.34f),
                    style = Stroke(width = stroke),
                )
            }
            // Wide frog head
            drawOval(
                color = frogBody,
                topLeft = Offset(c.x - r * 0.66f, c.y - r * 0.34f),
                size = Size(r * 1.32f, r * 0.94f),
            )
            // Cream chin / smile patch
            drawOval(
                color = frogBelly,
                topLeft = Offset(c.x - r * 0.46f, c.y + r * 0.08f),
                size = Size(r * 0.92f, r * 0.48f),
            )
            drawOval(
                color = outline,
                topLeft = Offset(c.x - r * 0.66f, c.y - r * 0.34f),
                size = Size(r * 1.32f, r * 0.94f),
                style = Stroke(width = stroke),
            )
            // Big white eyes + dark pupils
            listOf(-1f, 1f).forEach { dir ->
                val ex = c.x + dir * r * 0.32f
                val ey = c.y - r * 0.34f
                drawCircle(color = Color.White, radius = r * 0.165f, center = Offset(ex, ey))
                drawCircle(color = outline, radius = r * 0.085f, center = Offset(ex, ey))
                drawCircle(color = Color.White, radius = r * 0.032f, center = Offset(ex - r * 0.03f, ey - r * 0.03f))
                // Rosy cheek
                drawOval(
                    color = Color(0xFFFB7185).copy(alpha = 0.55f),
                    topLeft = Offset(c.x + dir * r * 0.38f - r * 0.12f, c.y + r * 0.06f),
                    size = Size(r * 0.24f, r * 0.14f),
                )
            }
            // Big friendly smile
            drawArc(
                color = outline,
                startAngle = 12f,
                sweepAngle = 156f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.32f, c.y - r * 0.02f),
                size = Size(r * 0.64f, r * 0.36f),
                style = Stroke(width = stroke * 0.95f, cap = StrokeCap.Round),
            )
        }

        LudoColor.YELLOW -> {
            // Lion (Gold): warm amber scalloped mane, golden face, cute ears & friendly muzzle
            val maneColor = Color(0xFFD97706)
            val faceColor = Color(0xFFFDE68A)
            val muzzleColor = Color(0xFFFFFBEB)
            // Scalloped mane
            for (i in 0 until 10) {
                val a = i * (2.0 * PI / 10.0)
                val mx = c.x + (cos(a) * r * 0.46f).toFloat()
                val my = c.y - r * 0.02f + (sin(a) * r * 0.46f).toFloat()
                drawCircle(color = maneColor, radius = r * 0.30f, center = Offset(mx, my))
                drawCircle(
                    color = outline,
                    radius = r * 0.30f,
                    center = Offset(mx, my),
                    style = Stroke(width = stroke * 0.85f),
                )
            }
            drawCircle(color = maneColor, radius = r * 0.54f, center = Offset(c.x, c.y - r * 0.02f))
            // Rounded ears peeking above face
            listOf(-1f, 1f).forEach { dir ->
                val ex = c.x + dir * r * 0.38f
                val ey = c.y - r * 0.42f
                drawCircle(color = faceColor, radius = r * 0.15f, center = Offset(ex, ey))
                drawCircle(color = maneColor, radius = r * 0.08f, center = Offset(ex, ey))
            }
            // Round face
            drawCircle(color = faceColor, radius = r * 0.48f, center = Offset(c.x, c.y + r * 0.02f))
            drawCircle(
                color = outline,
                radius = r * 0.48f,
                center = Offset(c.x, c.y + r * 0.02f),
                style = Stroke(width = stroke),
            )
            // Muzzle
            drawOval(
                color = muzzleColor,
                topLeft = Offset(c.x - r * 0.25f, c.y + r * 0.08f),
                size = Size(r * 0.50f, r * 0.32f),
            )
            // Eyes
            listOf(-1f, 1f).forEach { dir ->
                val ex = c.x + dir * r * 0.19f
                val ey = c.y - r * 0.08f
                drawCircle(color = outline, radius = r * 0.075f, center = Offset(ex, ey))
                drawCircle(color = Color.White, radius = r * 0.028f, center = Offset(ex - r * 0.02f, ey - r * 0.02f))
            }
            // Brown nose + smile
            workPath.rewind()
            workPath.moveTo(c.x - r * 0.09f, c.y + r * 0.10f)
            workPath.lineTo(c.x + r * 0.09f, c.y + r * 0.10f)
            workPath.lineTo(c.x, c.y + r * 0.20f)
            workPath.close()
            drawPath(path = workPath, color = Color(0xFF78350F))
            drawArc(
                color = outline,
                startAngle = 15f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.14f, c.y + r * 0.18f),
                size = Size(r * 0.28f, r * 0.15f),
                style = Stroke(width = stroke * 0.8f, cap = StrokeCap.Round),
            )
        }

        LudoColor.BLUE -> {
            // Penguin (Blue): cobalt-blue head, white face mask, bright amber diamond beak
            val navy = Color(0xFF0369A1)
            // Body / shoulders
            drawOval(
                color = navy,
                topLeft = Offset(c.x - r * 0.64f, c.y - r * 0.52f),
                size = Size(r * 1.28f, r * 1.48f),
            )
            // White face mask (two overlapping ovals + lower face)
            drawCircle(color = Color.White, radius = r * 0.30f, center = Offset(c.x - r * 0.18f, c.y - r * 0.04f))
            drawCircle(color = Color.White, radius = r * 0.30f, center = Offset(c.x + r * 0.18f, c.y - r * 0.04f))
            drawOval(
                color = Color.White,
                topLeft = Offset(c.x - r * 0.44f, c.y - r * 0.06f),
                size = Size(r * 0.88f, r * 0.68f),
            )
            drawOval(
                color = outline,
                topLeft = Offset(c.x - r * 0.64f, c.y - r * 0.52f),
                size = Size(r * 1.28f, r * 1.48f),
                style = Stroke(width = stroke),
            )
            // Eyes + rosy cheeks
            listOf(-1f, 1f).forEach { dir ->
                val ex = c.x + dir * r * 0.22f
                val ey = c.y - r * 0.08f
                drawCircle(color = outline, radius = r * 0.085f, center = Offset(ex, ey))
                drawCircle(color = Color.White, radius = r * 0.032f, center = Offset(ex - r * 0.02f, ey - r * 0.025f))
                drawOval(
                    color = Color(0xFFFDA4AF).copy(alpha = 0.7f),
                    topLeft = Offset(c.x + dir * r * 0.30f - r * 0.10f, c.y + r * 0.08f),
                    size = Size(r * 0.20f, r * 0.12f),
                )
            }
            // Cute orange diamond beak
            workPath.rewind()
            workPath.moveTo(c.x, c.y + r * 0.02f)
            workPath.lineTo(c.x + r * 0.17f, c.y + r * 0.14f)
            workPath.lineTo(c.x, c.y + r * 0.28f)
            workPath.lineTo(c.x - r * 0.17f, c.y + r * 0.14f)
            workPath.close()
            drawPath(path = workPath, color = Color(0xFFF59E0B))
            drawPath(path = workPath, color = outline, style = Stroke(width = stroke * 0.85f, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.drawHumanPortraitAvatar(
    color: LudoColor,
    c: Offset,
    r: Float,
    outline: Color,
    workPath: Path,
    auxPath: Path,
) {
    val stroke = (r * 0.082f).coerceAtLeast(1.0f)
    val skin = when (color) {
        LudoColor.RED -> Color(0xFFFCD5B5)
        LudoColor.GREEN -> Color(0xFFE8B48A)
        LudoColor.YELLOW -> Color(0xFFC68652)
        LudoColor.BLUE -> Color(0xFFFFDFC4)
    }

    // Shoulders / shirt in player's court color
    drawOval(
        color = color.fillColor,
        topLeft = Offset(c.x - r * 0.72f, c.y + r * 0.36f),
        size = Size(r * 1.44f, r * 0.90f),
    )
    drawOval(
        color = outline,
        topLeft = Offset(c.x - r * 0.72f, c.y + r * 0.36f),
        size = Size(r * 1.44f, r * 0.90f),
        style = Stroke(width = stroke),
    )
    // White shirt collar notch
    workPath.rewind()
    workPath.moveTo(c.x - r * 0.18f, c.y + r * 0.42f)
    workPath.lineTo(c.x, c.y + r * 0.58f)
    workPath.lineTo(c.x + r * 0.18f, c.y + r * 0.42f)
    workPath.close()
    drawPath(path = workPath, color = Color.White.copy(alpha = 0.85f))

    // Back hair silhouette per character
    val hairColor = when (color) {
        LudoColor.RED -> Color(0xFF4A2511)
        LudoColor.GREEN -> Color(0xFF3B1F1E)
        LudoColor.YELLOW -> Color(0xFF2B1B12)
        LudoColor.BLUE -> Color(0xFF1E293B)
    }
    if (color == LudoColor.GREEN || color == LudoColor.YELLOW) {
        drawCircle(color = hairColor, radius = r * 0.54f, center = Offset(c.x, c.y - r * 0.08f))
    }

    // Face
    drawOval(
        color = skin,
        topLeft = Offset(c.x - r * 0.42f, c.y - r * 0.40f),
        size = Size(r * 0.84f, r * 0.88f),
    )
    drawOval(
        color = outline,
        topLeft = Offset(c.x - r * 0.42f, c.y - r * 0.40f),
        size = Size(r * 0.84f, r * 0.88f),
        style = Stroke(width = stroke),
    )

    // Distinct hairstyle & color-coordinated headwear/accessory
    when (color) {
        LudoColor.RED -> {
            // Crimson sporty cap + dark hair side tufts
            drawCircle(color = hairColor, radius = r * 0.13f, center = Offset(c.x - r * 0.38f, c.y - r * 0.06f))
            drawCircle(color = hairColor, radius = r * 0.13f, center = Offset(c.x + r * 0.38f, c.y - r * 0.06f))
            drawArc(
                color = color.fillColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(c.x - r * 0.48f, c.y - r * 0.66f),
                size = Size(r * 0.96f, r * 0.72f),
            )
            // White front badge on cap
            drawCircle(color = Color.White, radius = r * 0.10f, center = Offset(c.x, c.y - r * 0.45f))
            // Cap brim
            drawRoundRect(
                color = Color(0xFF9A3412),
                topLeft = Offset(c.x - r * 0.48f, c.y - r * 0.34f),
                size = Size(r * 0.96f, r * 0.13f),
                cornerRadius = CornerRadius(r * 0.06f, r * 0.06f),
            )
            drawRoundRect(
                color = outline,
                topLeft = Offset(c.x - r * 0.48f, c.y - r * 0.34f),
                size = Size(r * 0.96f, r * 0.13f),
                cornerRadius = CornerRadius(r * 0.06f, r * 0.06f),
                style = Stroke(width = stroke * 0.85f),
            )
        }

        LudoColor.GREEN -> {
            // Tousled curls + stylish emerald-rimmed glasses
            listOf(-0.26f, 0f, 0.26f).forEach { hx ->
                drawCircle(color = hairColor, radius = r * 0.22f, center = Offset(c.x + r * hx, c.y - r * 0.44f))
            }
            // Emerald glasses bridge & lenses
            drawLine(
                color = color.fillColor,
                start = Offset(c.x - r * 0.06f, c.y - r * 0.04f),
                end = Offset(c.x + r * 0.06f, c.y - r * 0.04f),
                strokeWidth = stroke * 1.1f,
            )
            listOf(-1f, 1f).forEach { dir ->
                val gx = c.x + dir * r * 0.19f
                val gy = c.y - r * 0.04f
                drawCircle(color = Color.White.copy(alpha = 0.35f), radius = r * 0.145f, center = Offset(gx, gy))
                drawCircle(
                    color = color.fillColor,
                    radius = r * 0.145f,
                    center = Offset(gx, gy),
                    style = Stroke(width = stroke * 1.1f),
                )
            }
        }

        LudoColor.YELLOW -> {
            // Swept hair with golden headband & star clip
            drawArc(
                color = hairColor,
                startAngle = 175f,
                sweepAngle = 190f,
                useCenter = true,
                topLeft = Offset(c.x - r * 0.46f, c.y - r * 0.56f),
                size = Size(r * 0.92f, r * 0.58f),
            )
            // Golden headband
            drawRoundRect(
                color = color.fillColor,
                topLeft = Offset(c.x - r * 0.43f, c.y - r * 0.33f),
                size = Size(r * 0.86f, r * 0.12f),
                cornerRadius = CornerRadius(r * 0.06f, r * 0.06f),
            )
            drawRoundRect(
                color = outline,
                topLeft = Offset(c.x - r * 0.43f, c.y - r * 0.33f),
                size = Size(r * 0.86f, r * 0.12f),
                cornerRadius = CornerRadius(r * 0.06f, r * 0.06f),
                style = Stroke(width = stroke * 0.7f),
            )
            drawCircle(color = Color(0xFFFEF08A), radius = r * 0.075f, center = Offset(c.x + r * 0.22f, c.y - r * 0.27f))
        }

        LudoColor.BLUE -> {
            // Sleek dark hair + royal-blue headphones
            drawArc(
                color = hairColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(c.x - r * 0.44f, c.y - r * 0.54f),
                size = Size(r * 0.88f, r * 0.54f),
            )
            // Headphone band
            drawArc(
                color = color.fillColor,
                startAngle = 185f,
                sweepAngle = 170f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.52f, c.y - r * 0.58f),
                size = Size(r * 1.04f, r * 0.90f),
                style = Stroke(width = stroke * 1.7f, cap = StrokeCap.Round),
            )
            // Ear cups
            listOf(-1f, 1f).forEach { dir ->
                val cx = c.x + dir * r * 0.44f - r * 0.10f
                drawRoundRect(
                    color = color.fillColor,
                    topLeft = Offset(cx, c.y - r * 0.18f),
                    size = Size(r * 0.20f, r * 0.34f),
                    cornerRadius = CornerRadius(r * 0.08f, r * 0.08f),
                )
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(cx, c.y - r * 0.18f),
                    size = Size(r * 0.20f, r * 0.34f),
                    cornerRadius = CornerRadius(r * 0.08f, r * 0.08f),
                    style = Stroke(width = stroke * 0.8f),
                )
            }
        }
    }

    // Expressive eyes + catchlights + warm smile (shared across all 4 portraits)
    listOf(-1f, 1f).forEach { dir ->
        val ex = c.x + dir * r * 0.19f
        val ey = c.y - r * 0.04f
        drawCircle(color = outline, radius = r * 0.068f, center = Offset(ex, ey))
        drawCircle(color = Color.White, radius = r * 0.025f, center = Offset(ex - r * 0.018f, ey - r * 0.02f))
        // Rosy cheek accent
        drawOval(
            color = Color(0xFFF43F5E).copy(alpha = 0.24f),
            topLeft = Offset(c.x + dir * r * 0.24f - r * 0.09f, c.y + r * 0.08f),
            size = Size(r * 0.18f, r * 0.10f),
        )
    }
    drawArc(
        color = outline,
        startAngle = 15f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(c.x - r * 0.17f, c.y + r * 0.08f),
        size = Size(r * 0.34f, r * 0.20f),
        style = Stroke(width = stroke * 0.9f, cap = StrokeCap.Round),
    )
}

/**
 * Glossy white 2.5D comic speech bubble with a thick dark outline and bottom-left tail
 * rendering a crisp native color emoji via Compose [Text].
 */
@Composable
fun EmojiSpeechBubble(
    emoji: String,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val bubblePath = remember { Path() }
    val tailPath = remember { Path() }

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDescriptionText },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val outline = Color(0xFF111827)
            val outlineStroke = 2.4.dp.toPx()
            val bodyW = w * 0.88f
            val bodyH = h * 0.72f
            val bodyLeft = (w - bodyW) / 2f
            val bodyTop = h * 0.04f
            val corner = w * 0.26f

            bubblePath.rewind()
            bubblePath.addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = bodyLeft,
                    top = bodyTop,
                    right = bodyLeft + bodyW,
                    bottom = bodyTop + bodyH,
                    cornerRadius = CornerRadius(corner, corner),
                ),
            )

            tailPath.rewind()
            tailPath.moveTo(w * 0.25f, bodyTop + bodyH * 0.78f)
            tailPath.lineTo(w * 0.14f, h * 0.95f)
            tailPath.lineTo(w * 0.45f, bodyTop + bodyH * 0.88f)
            tailPath.close()

            // Drop shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.22f),
                topLeft = Offset(bodyLeft + 1.5f, bodyTop + 3.5.dp.toPx()),
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(corner, corner),
            )

            // Seamless outer dark comic outline (drawn at 2x stroke before fill so tail + body join seamlessly)
            drawPath(
                path = tailPath,
                color = outline,
                style = Stroke(width = outlineStroke * 2f, join = StrokeJoin.Round),
            )
            drawPath(
                path = bubblePath,
                color = outline,
                style = Stroke(width = outlineStroke * 2f, join = StrokeJoin.Round),
            )

            // Subtle 2.5D bottom lip inside bubble
            drawRoundRect(
                color = Color(0xFFE2E8F0),
                topLeft = Offset(bodyLeft, bodyTop + 2.dp.toPx()),
                size = Size(bodyW, bodyH - 1.dp.toPx()),
                cornerRadius = CornerRadius(corner, corner),
            )

            // Glossy white bubble + tail fill
            drawPath(path = tailPath, color = Color.White)
            drawPath(path = bubblePath, color = Color.White)

            // Subtle top gloss highlight
            drawRoundRect(
                color = Color.White.copy(alpha = 0.9f),
                topLeft = Offset(bodyLeft + bodyW * 0.14f, bodyTop + bodyH * 0.08f),
                size = Size(bodyW * 0.72f, bodyH * 0.18f),
                cornerRadius = CornerRadius(corner * 0.5f, corner * 0.5f),
            )
        }

        Text(
            text = emoji,
            fontSize = (size.value * 0.46f).sp,
            modifier = Modifier.padding(bottom = size * 0.18f),
        )
    }
}
