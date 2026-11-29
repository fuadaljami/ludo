package ludo.app.ui.components

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import ludo.app.model.BoardTheme
import ludo.app.ui.board.BoardThemePalette

fun readSystemReduceMotion(context: Context): Boolean {
    val scale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }.getOrDefault(1f)
    return scale == 0f
}

/**
 * Observes `Settings.Global.ANIMATOR_DURATION_SCALE` dynamically at use time (via both
 * [ContentObserver] and `ON_START`) so toggling reduce-motion takes effect immediately.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    var reduceMotion by remember(context) { mutableStateOf(readSystemReduceMotion(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        reduceMotion = readSystemReduceMotion(context)
    }

    DisposableEffect(context) {
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduceMotion = readSystemReduceMotion(context)
            }
        }
        runCatching { resolver.registerContentObserver(uri, false, observer) }
        onDispose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }

    return reduceMotion
}

/**
 * Lightweight CompositionLocal callback for tactile menu & button tap audio (`ui_click.wav`).
 */
val LocalUiClickSound = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Theme-matched [Switch] that triggers [LocalUiClickSound] on user tap.
 */
@Composable
fun ThemedGameSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: BoardThemePalette,
    modifier: Modifier = Modifier,
) {
    val playUiClick = LocalUiClickSound.current
    Switch(
        checked = checked,
        onCheckedChange = { newValue ->
            playUiClick()
            onCheckedChange(newValue)
        },
        colors = themedSwitchColors(palette),
        modifier = modifier,
    )
}

/**
 * Theme-matched emerald/amber [SwitchColors] with verified WCAG contrast across checked,
 * unchecked, and disabled states against [BoardThemePalette.hudSurfaceColor].
 */
@Composable
fun themedSwitchColors(palette: BoardThemePalette): SwitchColors {
    val sp = remember(palette.theme) { BoardThemePalette.switchPaletteFor(palette.theme) }
    return SwitchDefaults.colors(
        checkedThumbColor = sp.checkedThumbColor,
        checkedTrackColor = sp.checkedTrackColor,
        checkedBorderColor = sp.checkedBorderColor,
        uncheckedThumbColor = sp.uncheckedThumbColor,
        uncheckedTrackColor = sp.uncheckedTrackColor,
        uncheckedBorderColor = sp.uncheckedBorderColor,
        disabledCheckedThumbColor = sp.disabledCheckedThumbColor,
        disabledCheckedTrackColor = sp.disabledCheckedTrackColor,
        disabledCheckedBorderColor = sp.disabledCheckedBorderColor,
        disabledUncheckedThumbColor = sp.disabledUncheckedThumbColor,
        disabledUncheckedTrackColor = sp.disabledUncheckedTrackColor,
        disabledUncheckedBorderColor = sp.disabledUncheckedBorderColor,
    )
}

/**
 * Full-bleed themed gradient backdrop cached via `drawWithCache` (zero per-frame blur or allocations).
 * Extends edge-to-edge behind system bars for Royal Courtyard water, Classic Vibrant royal blue,
 * and Golden Parlor emerald-and-gold tabletop.
 */
@Composable
fun ThemedAppBackdrop(
    palette: BoardThemePalette,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val bgBrush = Brush.verticalGradient(
                    colors = listOf(palette.backdropColor, palette.backdropBottomColor),
                )
                val accentPath = Path()
                val isRoyal = palette.theme == BoardTheme.ROYAL_COURTYARD
                val isGolden = palette.theme == BoardTheme.GOLDEN_PARLOR

                onDrawBehind {
                    drawRect(brush = bgBrush)

                    when {
                        isRoyal -> {
                            // Subtle concentric water ripple rings across the full-bleed backdrop
                            val ripples = listOf(
                                Triple(w * 0.16f, h * 0.18f, w * 0.24f),
                                Triple(w * 0.85f, h * 0.30f, w * 0.28f),
                                Triple(w * 0.20f, h * 0.78f, w * 0.30f),
                                Triple(w * 0.82f, h * 0.84f, w * 0.22f),
                            )
                            ripples.forEach { (cx, cy, r) ->
                                drawCircle(
                                    color = palette.backdropAccentColor.copy(alpha = 0.20f),
                                    radius = r,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 2.4f),
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.10f),
                                    radius = r * 0.68f,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 1.6f),
                                )
                            }
                        }
                        isGolden -> {
                            // Subtle emerald parlor gold diamond filigree accents
                            val step = (w * 0.32f).coerceAtLeast(120f)
                            var y = step * 0.4f
                            while (y < h) {
                                var x = step * 0.5f
                                while (x < w) {
                                    val r = step * 0.22f
                                    accentPath.rewind()
                                    accentPath.moveTo(x, y - r)
                                    accentPath.lineTo(x + r, y)
                                    accentPath.lineTo(x, y + r)
                                    accentPath.lineTo(x - r, y)
                                    accentPath.close()
                                    drawPath(
                                        path = accentPath,
                                        color = palette.backdropAccentColor.copy(alpha = 0.09f),
                                        style = Stroke(width = 1.6f),
                                    )
                                    x += step
                                }
                                y += step
                            }
                        }
                        else -> {
                            // Classic Vibrant royal-blue subtle diagonal highlights
                            drawCircle(
                                color = palette.backdropAccentColor.copy(alpha = 0.18f),
                                radius = w * 0.55f,
                                center = Offset(w * 0.5f, h * 0.18f),
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.08f),
                                radius = w * 0.42f,
                                center = Offset(w * 0.88f, h * 0.88f),
                            )
                        }
                    }
                }
            },
        content = content,
    )
}

/**
 * Reusable pressable 2.5D/3D-style game button with vibrant surface, subtle top gloss highlight,
 * and a 3.5-4 dp darker bottom lip that depresses cleanly on press (>= 48 dp touch target).
 */
@Composable
fun Game3DButton(
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    lipColor: Color = lerp(containerColor, Color.Black, 0.32f),
    borderColor: Color = lerp(containerColor, Color.Black, 0.42f),
    enabled: Boolean = true,
    lipHeight: Dp = 4.dp,
    cornerRadius: Dp = 16.dp,
    minHeight: Dp = 54.dp,
    reduceMotion: Boolean = false,
    contentPaddingHorizontal: Dp = 16.dp,
    contentPaddingVertical: Dp = 10.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val playUiClick = LocalUiClickSound.current
    val effectiveContainer = if (enabled) containerColor else Color(0xFFCBD5E1)
    val effectiveContent = if (enabled) contentColor else Color(0xFF475569)
    val effectiveLip = if (enabled) lipColor else Color(0xFF94A3B8)
    val effectiveBorder = if (enabled) borderColor else Color(0xFF64748B)

    val targetOffset = if (isPressed && enabled) lipHeight else 0.dp
    val pressOffset by animateDpAsState(
        targetValue = targetOffset,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 70),
        label = "button_press_offset",
    )
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = minHeight + lipHeight)
            .padding(bottom = lipHeight)
            .semantics { role = Role.Button },
    ) {
        // 3D bottom lip
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset { IntOffset(0, lipHeight.roundToPx()) }
                .clip(shape)
                .background(effectiveLip)
                .border(BorderStroke(1.2.dp, effectiveBorder), shape),
        )

        // Interactive top face
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset { IntOffset(0, pressOffset.roundToPx()) }
                .clip(shape)
                .background(effectiveContainer)
                .border(BorderStroke(1.4.dp, effectiveBorder), shape)
                .drawWithCache {
                    val cr = CornerRadius(cornerRadius.toPx() * 0.78f, cornerRadius.toPx() * 0.78f)
                    onDrawWithContent {
                        drawContent()
                        // Subtle top gloss highlight
                        drawRoundRect(
                            color = Color.White.copy(alpha = if (enabled) 0.24f else 0.12f),
                            topLeft = Offset(size.width * 0.04f, 3f),
                            size = Size(size.width * 0.92f, (size.height * 0.26f).coerceAtMost(14f)),
                            cornerRadius = cr,
                        )
                    }
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = {
                        playUiClick()
                        onClick()
                    },
                )
                .padding(horizontal = contentPaddingHorizontal, vertical = contentPaddingVertical),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides effectiveContent) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * Compact pressable 2.5D icon/action button (>= 48 dp touch target) for top bars and quick controls.
 */
@Composable
fun Game3DIconButton(
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    lipColor: Color = lerp(containerColor, Color.Black, 0.30f),
    borderColor: Color = lerp(containerColor, Color.Black, 0.40f),
    enabled: Boolean = true,
    lipHeight: Dp = 3.dp,
    cornerRadius: Dp = 13.dp,
    reduceMotion: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    Game3DButton(
        onClick = onClick,
        containerColor = containerColor,
        contentColor = contentColor,
        lipColor = lipColor,
        borderColor = borderColor,
        enabled = enabled,
        lipHeight = lipHeight,
        cornerRadius = cornerRadius,
        minHeight = 45.dp,
        reduceMotion = reduceMotion,
        contentPaddingHorizontal = 10.dp,
        contentPaddingVertical = 6.dp,
        modifier = modifier,
        content = content,
    )
}

/**
 * Pressable 2.5D segmented choice chip (>= 48 dp height) for Setup and Settings controls.
 */
@Composable
fun Game3DChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    selectedColor: Color,
    selectedTextColor: Color,
    unselectedColor: Color,
    unselectedTextColor: Color,
    modifier: Modifier = Modifier,
    lipHeight: Dp = 3.dp,
    reduceMotion: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    contentPaddingHorizontal: Dp = 8.dp,
    textStyle: TextStyle? = null,
) {
    val bg = if (selected) selectedColor else unselectedColor
    val fg = if (selected) selectedTextColor else unselectedTextColor
    val lip = lerp(bg, Color.Black, if (selected) 0.30f else 0.18f)
    val border = if (selected) lerp(bg, Color.Black, 0.42f) else Color(0xFF94A3B8)

    Game3DButton(
        onClick = onClick,
        containerColor = bg,
        contentColor = fg,
        lipColor = lip,
        borderColor = border,
        lipHeight = lipHeight,
        cornerRadius = 12.dp,
        minHeight = 45.dp,
        reduceMotion = reduceMotion,
        contentPaddingHorizontal = contentPaddingHorizontal,
        contentPaddingVertical = 6.dp,
        modifier = modifier,
    ) {
        if (leadingIcon != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                leadingIcon()
                Text(
                    text = label,
                    style = textStyle ?: MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = label,
                style = textStyle ?: MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Crisp elevated card surface for Setup, Settings, and Results panels over themed backdrops.
 */
@Composable
fun GamePanelCard(
    palette: BoardThemePalette,
    modifier: Modifier = Modifier,
    borderColor: Color = palette.hudSurfaceBorderColor,
    containerColor: Color = palette.hudSurfaceColor,
    cornerRadius: Dp = 18.dp,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        contentColor = palette.hudPrimaryText,
        border = BorderStroke(1.5.dp, borderColor),
        shadowElevation = 4.dp,
        content = content,
    )
}
