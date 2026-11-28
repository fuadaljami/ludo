package ludo.app.ui.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ludo.app.model.LudoColor
import ludo.app.model.PlayerController
import ludo.app.model.PlayerUiInfo
import ludo.app.model.TokenMarker

/**
 * Small color-blind-safe token swatch showing both [LudoColor.fillColor] and [LudoColor.marker].
 */
@Composable
fun TokenMarkerSwatch(
    color: LudoColor,
    modifier: Modifier = Modifier,
    sizeDp: Int = 22,
) {
    val path = remember { Path() }
    Canvas(modifier = modifier.size(sizeDp.dp)) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = color.fillColor, radius = radius, center = center)
        drawCircle(color = Color.White, radius = radius, center = center, style = Stroke(width = 1.8f))
        drawCircle(color = Color.Black.copy(alpha = 0.45f), radius = radius, center = center, style = Stroke(width = 1.1f))
        val markerRadius = radius * 0.46f
        when (color.marker) {
            TokenMarker.CIRCLE -> {
                drawCircle(
                    color = color.onFillColor,
                    radius = markerRadius,
                    center = center,
                    style = Stroke(width = (markerRadius * 0.42f).coerceAtLeast(1.6f)),
                )
            }
            TokenMarker.TRIANGLE -> {
                path.rewind()
                path.moveTo(center.x, center.y - markerRadius)
                path.lineTo(center.x + markerRadius * 0.9f, center.y + markerRadius * 0.78f)
                path.lineTo(center.x - markerRadius * 0.9f, center.y + markerRadius * 0.78f)
                path.close()
                drawPath(path = path, color = color.onFillColor)
            }
            TokenMarker.DIAMOND -> {
                path.rewind()
                path.moveTo(center.x, center.y - markerRadius)
                path.lineTo(center.x + markerRadius, center.y)
                path.lineTo(center.x, center.y + markerRadius)
                path.lineTo(center.x - markerRadius, center.y)
                path.close()
                drawPath(path = path, color = color.onFillColor)
            }
            TokenMarker.SQUARE -> {
                val half = markerRadius * 0.78f
                drawRect(
                    color = color.onFillColor,
                    topLeft = Offset(center.x - half, center.y - half),
                    size = Size(half * 2f, half * 2f),
                )
            }
        }
    }
}

/**
 * Pure 2D vector classic Ludo pawn emblem used across Home and Results screens.
 */
@Composable
fun VectorPawnEmblem(
    color: LudoColor,
    modifier: Modifier = Modifier,
    sizeDp: Int = 36,
) {
    val bodyPath = remember { Path() }
    val markerPath = remember { Path() }
    Canvas(modifier = modifier.size(sizeDp.dp)) {
        val r = size.minDimension * 0.38f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseCenter = Offset(cx, cy + r * 0.34f)
        val baseRadius = r * 0.96f
        val headCenter = Offset(cx, cy - r * 0.24f)
        val headRadius = r * 0.68f

        drawCircle(
            color = Color.Black.copy(alpha = 0.22f),
            radius = baseRadius,
            center = Offset(baseCenter.x + r * 0.08f, baseCenter.y + r * 0.16f),
        )
        drawCircle(color = color.fillColor, radius = baseRadius, center = baseCenter)
        drawCircle(
            color = Color(0xFF14181F),
            radius = baseRadius,
            center = baseCenter,
            style = Stroke(width = 2f),
        )

        bodyPath.rewind()
        bodyPath.moveTo(baseCenter.x - baseRadius * 0.72f, baseCenter.y)
        bodyPath.quadraticTo(
            cx - headRadius * 0.52f,
            cy,
            headCenter.x - headRadius * 0.88f,
            headCenter.y + headRadius * 0.18f,
        )
        bodyPath.lineTo(headCenter.x + headRadius * 0.88f, headCenter.y + headRadius * 0.18f)
        bodyPath.quadraticTo(
            cx + headRadius * 0.52f,
            cy,
            baseCenter.x + baseRadius * 0.72f,
            baseCenter.y,
        )
        bodyPath.close()
        drawPath(path = bodyPath, color = color.fillColor)
        drawPath(
            path = bodyPath,
            color = Color(0xFF14181F),
            style = Stroke(width = 1.6f, join = StrokeJoin.Round),
        )

        drawCircle(color = color.fillColor, radius = headRadius, center = headCenter)
        drawCircle(
            color = Color.White.copy(alpha = 0.75f),
            radius = headRadius * 0.90f,
            center = headCenter,
            style = Stroke(width = 1.3f),
        )
        drawCircle(
            color = Color(0xFF14181F),
            radius = headRadius,
            center = headCenter,
            style = Stroke(width = 1.8f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.36f),
            radius = headRadius * 0.24f,
            center = Offset(headCenter.x - headRadius * 0.34f, headCenter.y - headRadius * 0.34f),
        )

        val mr = headRadius * 0.46f
        when (color.marker) {
            TokenMarker.CIRCLE -> drawCircle(
                color = color.onFillColor,
                radius = mr,
                center = headCenter,
                style = Stroke(width = 1.8f),
            )
            TokenMarker.TRIANGLE -> {
                markerPath.rewind()
                markerPath.moveTo(headCenter.x, headCenter.y - mr)
                markerPath.lineTo(headCenter.x + mr * 0.9f, headCenter.y + mr * 0.78f)
                markerPath.lineTo(headCenter.x - mr * 0.9f, headCenter.y + mr * 0.78f)
                markerPath.close()
                drawPath(path = markerPath, color = color.onFillColor)
            }
            TokenMarker.DIAMOND -> {
                markerPath.rewind()
                markerPath.moveTo(headCenter.x, headCenter.y - mr)
                markerPath.lineTo(headCenter.x + mr, headCenter.y)
                markerPath.lineTo(headCenter.x, headCenter.y + mr)
                markerPath.lineTo(headCenter.x - mr, headCenter.y)
                markerPath.close()
                drawPath(path = markerPath, color = color.onFillColor)
            }
            TokenMarker.SQUARE -> {
                val half = mr * 0.78f
                drawRect(
                    color = color.onFillColor,
                    topLeft = Offset(headCenter.x - half, headCenter.y - half),
                    size = Size(half * 2f, half * 2f),
                )
            }
        }
    }
}

/**
 * Physical-looking 2D vector pipped die face reused by both the in-yard die and external tray fallback.
 */
@Composable
fun PhysicalDiceFaceCanvas(
    value: Int?,
    faceColor: Color,
    borderColor: Color,
    pipColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(w * 0.22f, h * 0.22f)
        val pipRadius = size.minDimension * 0.105f

        // Subtle beveled bottom shadow lip
        drawRoundRect(
            color = borderColor.copy(alpha = 0.28f),
            topLeft = Offset(0f, h * 0.06f),
            size = size,
            cornerRadius = corner,
        )
        drawRoundRect(
            color = faceColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
            style = Stroke(width = 2.2f),
        )

        val left = w * 0.27f
        val midX = w * 0.50f
        val right = w * 0.73f
        val top = h * 0.27f
        val midY = h * 0.50f
        val bottom = h * 0.73f

        val pips: List<Offset> = when (value) {
            1 -> listOf(Offset(midX, midY))
            2 -> listOf(Offset(left, top), Offset(right, bottom))
            3 -> listOf(Offset(left, top), Offset(midX, midY), Offset(right, bottom))
            4 -> listOf(Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom))
            5 -> listOf(
                Offset(left, top),
                Offset(right, top),
                Offset(midX, midY),
                Offset(left, bottom),
                Offset(right, bottom),
            )
            6 -> listOf(
                Offset(left, top),
                Offset(right, top),
                Offset(left, midY),
                Offset(right, midY),
                Offset(left, bottom),
                Offset(right, bottom),
            )
            else -> listOf(Offset(midX, midY))
        }

        val alpha = if (value == null) 0.28f else 1f
        for (pip in pips) {
            drawCircle(
                color = pipColor.copy(alpha = alpha),
                radius = pipRadius,
                center = pip,
            )
        }
    }
}

/**
 * Interactive dice button (>= 48 dp target) for the external tray fallback (compact screens / 5-arm M6).
 */
@Composable
fun DiceControlButton(
    value: Int?,
    isRolling: Boolean,
    enabled: Boolean,
    activeColor: LudoColor,
    playerName: String,
    onRoll: () -> Unit,
    modifier: Modifier = Modifier,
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
        modifier = modifier
            .defaultMinSize(minWidth = 72.dp, minHeight = 72.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
            },
        shape = RoundedCornerShape(18.dp),
        color = if (enabled) activeColor.tintColor else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = if (enabled) 2.5.dp else 1.dp,
            color = if (enabled) activeColor.fillColor else MaterialTheme.colorScheme.outlineVariant,
        ),
        shadowElevation = if (enabled) 4.dp else 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PhysicalDiceFaceCanvas(
                value = value,
                faceColor = Color.White,
                borderColor = if (enabled) activeColor.fillColor else MaterialTheme.colorScheme.outline,
                pipColor = if (enabled) activeColor.fillColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = when {
                    isRolling -> "Rolling"
                    enabled -> "Roll"
                    value != null -> "Rolled $value"
                    else -> "Wait"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Color(0xFF1B1B1F) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Compact HUD chip showing a player's color/marker, name, finished count, and active turn ring.
 */
@Composable
fun PlayerHudChip(
    player: PlayerUiInfo,
    finishedCount: Int,
    isCurrentTurn: Boolean,
    rank: Int?,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (isCurrentTurn) player.color.tintColor else MaterialTheme.colorScheme.surfaceContainerLow
    val titleColor = if (isCurrentTurn) Color(0xFF1B1B1F) else MaterialTheme.colorScheme.onSurface
    val subtitleColor = if (isCurrentTurn) Color(0xFF474A52) else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = titleColor,
        border = BorderStroke(
            width = if (isCurrentTurn) 2.dp else 1.dp,
            color = if (isCurrentTurn) player.color.fillColor else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TokenMarkerSwatch(color = player.color, sizeDp = 18)
            Column {
                Text(
                    text = player.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isCurrentTurn) FontWeight.Bold else FontWeight.Medium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val statusText = when {
                    rank != null -> "Rank #$rank"
                    player.controller is PlayerController.Bot -> "${player.controller.difficulty.shortLabel} • $finishedCount/4"
                    else -> "$finishedCount/4 home"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor,
                )
            }
        }
    }
}
