package ludo.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ludo.app.model.AnimationSpeed
import ludo.app.model.AppSettings
import ludo.app.model.AvatarStyle
import ludo.app.model.BoardTheme
import ludo.app.model.LudoColor
import ludo.app.ui.board.BoardThemePalette
import ludo.app.ui.components.BackArrowIcon
import ludo.app.ui.components.Game3DChoiceChip
import ludo.app.ui.components.Game3DIconButton
import ludo.app.ui.components.GamePanelCard
import ludo.app.ui.components.LocalUiClickSound
import ludo.app.ui.components.PlayerAvatarMedallion
import ludo.app.ui.components.ThemedAppBackdrop
import ludo.app.ui.components.ThemedGameSwitch

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onSelectSpeed: (AnimationSpeed) -> Unit,
    onToggleAutoPlay: (Boolean) -> Unit,
    onSelectTheme: (BoardTheme) -> Unit,
    modifier: Modifier = Modifier,
    onSelectAvatarStyle: (AvatarStyle) -> Unit = {},
) {
    val palette = remember(settings.boardTheme) { BoardThemePalette.forTheme(settings.boardTheme) }

    ThemedAppBackdrop(palette = palette, modifier = modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Game3DIconButton(
                        onClick = onBack,
                        containerColor = palette.hudSurfaceColor,
                        contentColor = palette.hudPrimaryText,
                        lipColor = palette.hudSurfaceLipColor,
                        borderColor = palette.hudSurfaceBorderColor,
                        modifier = Modifier.semantics { contentDescription = "Back" },
                    ) {
                        BackArrowIcon(tint = palette.hudPrimaryText, size = 20.dp)
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.onBackdropTextPrimary,
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    GamePanelCard(palette = palette, cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Audio & Feedback",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.hudPrimaryText,
                            )

                            SettingToggleRow(
                                title = "Sound Effects",
                                subtitle = "Dice rattle, token hops, captures, and victory chime",
                                checked = settings.soundEnabled,
                                palette = palette,
                                onCheckedChange = onToggleSound,
                            )

                            SettingToggleRow(
                                title = "Haptic Feedback",
                                subtitle = "Subtle vibration on dice results and captures",
                                checked = settings.hapticsEnabled,
                                palette = palette,
                                onCheckedChange = onToggleHaptics,
                            )
                        }
                    }

                    GamePanelCard(palette = palette, cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Gameplay & Pace",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.hudPrimaryText,
                            )

                            Text(
                                text = "Animation Speed",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.hudSecondaryText,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AnimationSpeed.entries.forEach { speed ->
                                    Game3DChoiceChip(
                                        selected = settings.animationSpeed == speed,
                                        onClick = { onSelectSpeed(speed) },
                                        label = speed.label,
                                        selectedColor = palette.primaryActionColor,
                                        selectedTextColor = palette.onPrimaryActionText,
                                        unselectedColor = Color(0xFFF1F5F9),
                                        unselectedTextColor = Color(0xFF1E293B),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            SettingToggleRow(
                                title = "Auto-Play Single Legal Move",
                                subtitle = "Automatically move when all legal options share the same square",
                                checked = settings.autoPlaySingleMove,
                                palette = palette,
                                onCheckedChange = onToggleAutoPlay,
                            )
                        }
                    }

                    GamePanelCard(palette = palette, cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Avatar Style",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.hudPrimaryText,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AvatarStyle.entries.forEach { style ->
                                    val previewColor = if (style == AvatarStyle.MASCOTS) LudoColor.RED else LudoColor.BLUE
                                    Game3DChoiceChip(
                                        selected = settings.avatarStyle == style,
                                        onClick = { onSelectAvatarStyle(style) },
                                        label = style.displayName,
                                        selectedColor = palette.primaryActionColor,
                                        selectedTextColor = palette.onPrimaryActionText,
                                        unselectedColor = Color(0xFFF1F5F9),
                                        unselectedTextColor = Color(0xFF1E293B),
                                        contentPaddingHorizontal = 6.dp,
                                        textStyle = MaterialTheme.typography.labelMedium,
                                        leadingIcon = {
                                            PlayerAvatarMedallion(
                                                color = previewColor,
                                                avatarStyle = style,
                                                size = 22.dp,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    GamePanelCard(palette = palette, cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Board Theme",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.hudPrimaryText,
                            )
                            BoardTheme.entries.forEach { theme ->
                                BoardThemeOptionCard(
                                    theme = theme,
                                    selected = settings.boardTheme == theme,
                                    onSelect = { onSelectTheme(theme) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    palette: BoardThemePalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    val playUiClick = LocalUiClickSound.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable {
                playUiClick()
                onCheckedChange(!checked)
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = palette.hudPrimaryText,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.hudSecondaryText,
            )
        }
        ThemedGameSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            palette = palette,
            modifier = Modifier.semantics {
                contentDescription = title
            },
        )
    }
}

@Composable
fun BoardThemeOptionCard(
    theme: BoardTheme,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = BoardThemePalette.forTheme(theme)
    val playUiClick = LocalUiClickSound.current
    Surface(
        onClick = {
            playUiClick()
            onSelect()
        },
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .semantics {
                role = Role.RadioButton
                contentDescription = "Board theme ${theme.displayName}${if (selected) ", selected" else ""}"
            },
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            palette.backdropColor.copy(alpha = 0.12f)
        } else {
            Color(0xFFF8FAFC)
        },
        border = BorderStroke(
            width = if (selected) 2.2.dp else 1.dp,
            color = if (selected) palette.backdropColor else Color(0xFFCBD5E1),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BoardThemeSwatchPreview(palette = palette)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = theme.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = Color(0xFF1A1C1E),
                )
                Text(
                    text = theme.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF475569),
                )
            }
            if (selected) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.backdropColor,
                ) {
                    Text(
                        text = "Active",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.onBackdropTextPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun BoardThemeSwatchPreview(
    palette: BoardThemePalette,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(54.dp)) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(w * 0.18f, h * 0.18f)

        // Full-bleed themed backdrop
        drawRoundRect(
            color = palette.backdropColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
        )

        // Mini raised 2.5D board slab inside backdrop
        val pad = w * 0.10f
        val slabW = w - pad * 2f
        val slabH = h - pad * 2f
        val slabCorner = CornerRadius(w * 0.12f, h * 0.12f)
        drawRoundRect(
            color = palette.boardSlabLipColor,
            topLeft = Offset(pad, pad + h * 0.05f),
            size = Size(slabW, slabH),
            cornerRadius = slabCorner,
        )
        drawRoundRect(
            color = palette.boardFrameColor,
            topLeft = Offset(pad, pad),
            size = Size(slabW, slabH),
            cornerRadius = slabCorner,
        )

        // Yard block top-left
        drawRoundRect(
            color = LudoColor.GREEN.fillColor,
            topLeft = Offset(w * 0.15f, h * 0.15f),
            size = Size(w * 0.28f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.06f, h * 0.06f),
        )
        // Yard block bottom-right
        drawRoundRect(
            color = LudoColor.BLUE.fillColor,
            topLeft = Offset(w * 0.57f, h * 0.57f),
            size = Size(w * 0.28f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.06f, h * 0.06f),
        )

        // Optional wood bridge accent for Royal Courtyard
        palette.bridgeWoodColor?.let { bridgeColor ->
            drawRect(
                color = bridgeColor,
                topLeft = Offset(w * 0.43f, h * 0.24f),
                size = Size(w * 0.14f, h * 0.10f),
            )
        }

        // Checkered track tiles
        drawRoundRect(
            color = palette.trackTilePrimary,
            topLeft = Offset(w * 0.56f, h * 0.16f),
            size = Size(w * 0.26f, h * 0.26f),
            cornerRadius = CornerRadius(w * 0.05f, h * 0.05f),
        )
        drawRoundRect(
            color = palette.trackTileAlternate,
            topLeft = Offset(w * 0.18f, h * 0.56f),
            size = Size(w * 0.26f, h * 0.26f),
            cornerRadius = CornerRadius(w * 0.05f, h * 0.05f),
        )

        // Mini standing pawn badge
        val pawnRadius = w * 0.09f
        val pawnCenter = Offset(w * 0.69f, h * 0.28f)
        drawCircle(color = LudoColor.RED.fillColor, radius = pawnRadius, center = pawnCenter)
        drawCircle(
            color = palette.pawnOutlineColor,
            radius = pawnRadius,
            center = pawnCenter,
            style = Stroke(width = 1.6f),
        )

        drawRoundRect(
            color = palette.boardFrameBorderColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
            style = Stroke(width = 1.8f),
        )
    }
}
