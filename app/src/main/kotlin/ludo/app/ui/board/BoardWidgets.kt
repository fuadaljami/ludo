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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ludo.app.model.AvatarStyle
import ludo.app.model.LudoColor
import ludo.app.model.PlayerController
import ludo.app.model.PlayerUiInfo
import ludo.app.model.TokenMarker
import ludo.app.ui.components.PlayerAvatarMedallion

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
 * Draws a taller standing 2.5D vector Ludo pawn:
 * soft elliptical ground shadow, 3D rounded base ring, shaded tapered pin body,
 * glossy spherical head with specular highlight, crisp dark outline, and Okabe-Ito
 * geometric accessibility marker centered on the head.
 */
fun DrawScope.drawStandingPawn(
    center: Offset,
    radius: Float,
    color: LudoColor,
    outlineColor: Color,
    rimColor: Color,
    shadowColor: Color,
    bodyPath: Path,
    markerPath: Path,
    headPath: Path? = null,
) {
    val baseCenter = Offset(center.x, center.y + radius * 0.24f)
    val baseRadius = radius * 0.94f
    val baseHeight = baseRadius * 1.18f
    val skirtDrop = radius * 0.14f

    val headRadius = radius * 0.68f
    val headCenter = Offset(center.x, center.y - radius * 0.44f)

    val darkerShade = lerp(color.fillColor, Color.Black, 0.34f)
    val lighterShade = lerp(color.fillColor, Color.White, 0.28f)

    // 1. Soft elliptical ground shadow (two stepped translucent ovals, zero blur)
    drawOval(
        color = shadowColor.copy(alpha = shadowColor.alpha * 0.45f),
        topLeft = Offset(
            baseCenter.x - baseRadius * 1.06f + radius * 0.08f,
            baseCenter.y - baseHeight * 0.46f + skirtDrop + radius * 0.09f,
        ),
        size = Size(baseRadius * 2.12f, baseHeight * 1.08f),
    )
    drawOval(
        color = shadowColor,
        topLeft = Offset(
            baseCenter.x - baseRadius * 0.96f + radius * 0.06f,
            baseCenter.y - baseHeight * 0.42f + skirtDrop + radius * 0.06f,
        ),
        size = Size(baseRadius * 1.92f, baseHeight * 0.96f),
    )

    // 2. Rounded 3D base ring (bottom skirt + top bevel disc)
    drawOval(
        color = darkerShade,
        topLeft = Offset(baseCenter.x - baseRadius, baseCenter.y - baseHeight * 0.5f + skirtDrop),
        size = Size(baseRadius * 2f, baseHeight),
    )
    drawOval(
        color = outlineColor,
        topLeft = Offset(baseCenter.x - baseRadius, baseCenter.y - baseHeight * 0.5f + skirtDrop),
        size = Size(baseRadius * 2f, baseHeight),
        style = Stroke(width = (radius * 0.13f).coerceAtLeast(1.4f)),
    )
    drawOval(
        color = color.fillColor,
        topLeft = Offset(baseCenter.x - baseRadius, baseCenter.y - baseHeight * 0.5f),
        size = Size(baseRadius * 2f, baseHeight),
    )
    drawOval(
        color = lighterShade.copy(alpha = 0.55f),
        topLeft = Offset(baseCenter.x - baseRadius * 0.84f, baseCenter.y - baseHeight * 0.40f),
        size = Size(baseRadius * 1.68f, baseHeight * 0.72f),
        style = Stroke(width = (radius * 0.08f).coerceAtLeast(1f)),
    )
    drawOval(
        color = outlineColor,
        topLeft = Offset(baseCenter.x - baseRadius, baseCenter.y - baseHeight * 0.5f),
        size = Size(baseRadius * 2f, baseHeight),
        style = Stroke(width = (radius * 0.13f).coerceAtLeast(1.4f)),
    )

    // 3. Shaded tapered pin body bridging base ring to spherical head
    val neckY = headCenter.y + headRadius * 0.24f
    val neckHalfW = headRadius * 0.56f
    val baseAttachHalfW = baseRadius * 0.66f
    val midY = (baseCenter.y + neckY) * 0.5f

    bodyPath.rewind()
    bodyPath.moveTo(baseCenter.x - baseAttachHalfW, baseCenter.y - baseHeight * 0.04f)
    bodyPath.quadraticTo(
        center.x - neckHalfW * 0.86f,
        midY,
        headCenter.x - neckHalfW,
        neckY,
    )
    bodyPath.lineTo(headCenter.x + neckHalfW, neckY)
    bodyPath.quadraticTo(
        center.x + neckHalfW * 0.86f,
        midY,
        baseCenter.x + baseAttachHalfW,
        baseCenter.y - baseHeight * 0.04f,
    )
    bodyPath.close()
    drawPath(path = bodyPath, color = color.fillColor)

    // Right-side cylindrical shadow wedge on pin body
    val shadePath = headPath ?: bodyPath
    if (headPath != null) {
        shadePath.rewind()
        shadePath.moveTo(center.x + neckHalfW * 0.08f, neckY)
        shadePath.lineTo(headCenter.x + neckHalfW, neckY)
        shadePath.quadraticTo(
            center.x + neckHalfW * 0.86f,
            midY,
            baseCenter.x + baseAttachHalfW,
            baseCenter.y - baseHeight * 0.04f,
        )
        shadePath.lineTo(baseCenter.x + baseAttachHalfW * 0.14f, baseCenter.y - baseHeight * 0.02f)
        shadePath.close()
        drawPath(path = shadePath, color = Color.Black.copy(alpha = 0.20f))

        // Left-side cylindrical highlight sliver
        shadePath.rewind()
        shadePath.moveTo(baseCenter.x - baseAttachHalfW * 0.82f, baseCenter.y - baseHeight * 0.05f)
        shadePath.quadraticTo(
            center.x - neckHalfW * 0.72f,
            midY,
            headCenter.x - neckHalfW * 0.82f,
            neckY,
        )
        shadePath.lineTo(headCenter.x - neckHalfW * 0.34f, neckY)
        shadePath.quadraticTo(
            center.x - neckHalfW * 0.36f,
            midY,
            baseCenter.x - baseAttachHalfW * 0.42f,
            baseCenter.y - baseHeight * 0.05f,
        )
        shadePath.close()
        drawPath(path = shadePath, color = Color.White.copy(alpha = 0.24f))
    }

    drawPath(
        path = bodyPath,
        color = outlineColor,
        style = Stroke(width = (radius * 0.11f).coerceAtLeast(1.2f), join = StrokeJoin.Round),
    )

    // 4. Glossy spherical head
    drawCircle(color = color.fillColor, radius = headRadius, center = headCenter)
    // Lower-right spherical shadow crescent
    drawArc(
        color = Color.Black.copy(alpha = 0.18f),
        startAngle = -15f,
        sweepAngle = 145f,
        useCenter = false,
        topLeft = Offset(headCenter.x - headRadius * 0.86f, headCenter.y - headRadius * 0.86f),
        size = Size(headRadius * 1.72f, headRadius * 1.72f),
        style = Stroke(width = headRadius * 0.24f, cap = StrokeCap.Round),
    )
    // Inner top-left rim highlight
    drawCircle(
        color = rimColor.copy(alpha = 0.70f),
        radius = headRadius * 0.88f,
        center = headCenter,
        style = Stroke(width = (radius * 0.08f).coerceAtLeast(1.0f)),
    )
    // Crisp dark outline
    drawCircle(
        color = outlineColor,
        radius = headRadius,
        center = headCenter,
        style = Stroke(width = (radius * 0.13f).coerceAtLeast(1.4f)),
    )
    // Specular highlight dot on top-left of sphere
    drawOval(
        color = Color.White.copy(alpha = 0.48f),
        topLeft = Offset(headCenter.x - headRadius * 0.56f, headCenter.y - headRadius * 0.62f),
        size = Size(headRadius * 0.46f, headRadius * 0.30f),
    )

    // 5. Okabe-Ito geometric accessibility marker centered cleanly on the head
    drawPawnMarker(
        marker = color.marker,
        center = headCenter,
        radius = headRadius * 0.48f,
        color = color.onFillColor,
        path = markerPath,
    )
}

fun DrawScope.drawPawnMarker(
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
                style = Stroke(width = (radius * 0.44f).coerceAtLeast(1.6f)),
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

/**
 * Pure 2.5D vector standing Ludo pawn emblem used across Home, Setup, and Results screens.
 */
@Composable
fun VectorPawnEmblem(
    color: LudoColor,
    modifier: Modifier = Modifier,
    sizeDp: Int = 36,
) {
    val bodyPath = remember { Path() }
    val shadePath = remember { Path() }
    val markerPath = remember { Path() }
    Canvas(modifier = modifier.size(sizeDp.dp)) {
        drawStandingPawn(
            center = Offset(size.width / 2f, size.height * 0.56f),
            radius = size.minDimension * 0.36f,
            color = color,
            outlineColor = Color(0xFF14181F),
            rimColor = Color.White,
            shadowColor = Color(0x45000000),
            bodyPath = bodyPath,
            markerPath = markerPath,
            headPath = shadePath,
        )
    }
}

/**
 * Chunky shaded 3D-looking rounded white die face with high-contrast dark charcoal/black pips,
 * reused by the in-yard die, external tray fallback, and Recent Rolls strip.
 */
@Composable
fun PhysicalDiceFaceCanvas(
    value: Int?,
    faceColor: Color,
    borderColor: Color,
    pipColor: Color,
    modifier: Modifier = Modifier,
    lipColor: Color = Color(0xFFCBD5E1),
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(w * 0.24f, h * 0.24f)
        val pipRadius = size.minDimension * 0.125f
        val lipDrop = (h * 0.10f).coerceAtLeast(2f)
        val faceHeight = (h - lipDrop).coerceAtLeast(1f)

        // Drop shadow under die
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.20f),
            topLeft = Offset(0f, lipDrop * 1.15f),
            size = Size(w, faceHeight),
            cornerRadius = corner,
        )
        // 3D bottom lip
        drawRoundRect(
            color = lipColor,
            topLeft = Offset(0f, lipDrop),
            size = Size(w, faceHeight),
            cornerRadius = corner,
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(0f, lipDrop),
            size = Size(w, faceHeight),
            cornerRadius = corner,
            style = Stroke(width = 1.6f),
        )
        // Main top face
        drawRoundRect(
            color = faceColor,
            topLeft = Offset.Zero,
            size = Size(w, faceHeight),
            cornerRadius = corner,
        )
        // Subtle glossy top edge highlight
        drawRoundRect(
            color = Color.White.copy(alpha = 0.75f),
            topLeft = Offset(w * 0.08f, faceHeight * 0.06f),
            size = Size(w * 0.84f, faceHeight * 0.18f),
            cornerRadius = CornerRadius(w * 0.12f, h * 0.12f),
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset.Zero,
            size = Size(w, faceHeight),
            cornerRadius = corner,
            style = Stroke(width = 2.0f),
        )

        val left = w * 0.26f
        val midX = w * 0.50f
        val right = w * 0.74f
        val top = faceHeight * 0.26f
        val midY = faceHeight * 0.50f
        val bottom = faceHeight * 0.74f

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

        for (pip in pips) {
            drawCircle(
                color = pipColor,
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
    palette: BoardThemePalette = BoardThemePalette.RoyalCourtyard,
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
        color = if (enabled) activeColor.tintColor else palette.hudSurfaceColor,
        border = BorderStroke(
            width = if (enabled) 2.5.dp else 1.2.dp,
            color = if (enabled) activeColor.fillColor else palette.hudSurfaceBorderColor,
        ),
        shadowElevation = if (enabled) 4.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PhysicalDiceFaceCanvas(
                value = value,
                faceColor = palette.dieFaceBackground,
                borderColor = if (enabled) palette.dieBorderColor else palette.hudSecondaryText,
                pipColor = palette.diePipColor,
                lipColor = palette.dieLipColor,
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
                color = if (enabled) Color(0xFF1B1B1F) else palette.hudSecondaryText,
            )
        }
    }
}

/**
 * Warm cream 2.5D HUD chip showing a player's avatar medallion, leader crown, AI badge,
 * name, finished count, and active turn ring.
 */
@Composable
fun PlayerHudChip(
    player: PlayerUiInfo,
    finishedCount: Int,
    isCurrentTurn: Boolean,
    rank: Int?,
    modifier: Modifier = Modifier,
    palette: BoardThemePalette = BoardThemePalette.RoyalCourtyard,
    avatarStyle: AvatarStyle = AvatarStyle.MASCOTS,
    isLeader: Boolean = false,
) {
    val containerColor = if (isCurrentTurn) player.color.tintColor else palette.hudSurfaceColor
    val titleColor = if (isCurrentTurn) Color(0xFF1B1B1F) else palette.hudPrimaryText
    val subtitleColor = if (isCurrentTurn) Color(0xFF474A52) else palette.hudSecondaryText

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = titleColor,
        border = BorderStroke(
            width = if (isCurrentTurn) 2.2.dp else 1.4.dp,
            color = if (isCurrentTurn) player.color.fillColor else palette.hudSurfaceBorderColor,
        ),
        shadowElevation = if (isCurrentTurn) 4.dp else 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            PlayerAvatarMedallion(
                color = player.color,
                avatarStyle = avatarStyle,
                size = 28.dp,
                showLeaderCrown = isLeader,
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = player.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isCurrentTurn) FontWeight.Bold else FontWeight.SemiBold,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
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
                                color = titleColor,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                val statusText = when {
                    rank != null -> "Rank #$rank"
                    else -> "$finishedCount/4 home"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor,
                    maxLines = 1,
                )
            }
        }
    }
}
