package ludo.app.ui.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
        drawCircle(color = Color.White, radius = radius, center = center, style = Stroke(width = 2f))
        val markerRadius = radius * 0.46f
        when (color.marker) {
            TokenMarker.CIRCLE -> {
                drawCircle(
                    color = color.onFillColor,
                    radius = markerRadius,
                    center = center,
                    style = Stroke(width = (markerRadius * 0.42f).coerceAtLeast(1.8f)),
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
 * Interactive dice button (>= 48 dp target) displaying pips 1..6 and active player color framing.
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
            DiceFaceCanvas(
                value = value,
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
                color = if (enabled) activeColor.fillColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DiceFaceCanvas(
    value: Int?,
    pipColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val pipRadius = size.minDimension * 0.11f

        drawRoundRect(
            color = Color.White,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.22f, h * 0.22f),
        )
        drawRoundRect(
            color = pipColor.copy(alpha = 0.55f),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.22f, h * 0.22f),
            style = Stroke(width = 2.5f),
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
