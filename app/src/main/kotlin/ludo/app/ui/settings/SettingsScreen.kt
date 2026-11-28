package ludo.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ludo.app.model.AnimationSpeed
import ludo.app.model.AppSettings
import ludo.app.model.BoardTheme
import ludo.app.model.LudoColor
import ludo.app.ui.board.BoardThemePalette

@OptIn(ExperimentalMaterial3Api::class)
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
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Text("Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Audio & Feedback",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )

                        SettingToggleRow(
                            title = "Sound Effects",
                            subtitle = "Dice rattle, token hops, captures, and victory chime",
                            checked = settings.soundEnabled,
                            onCheckedChange = onToggleSound,
                        )

                        SettingToggleRow(
                            title = "Haptic Feedback",
                            subtitle = "Subtle vibration on dice results and captures",
                            checked = settings.hapticsEnabled,
                            onCheckedChange = onToggleHaptics,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Gameplay & Pace",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )

                        Text(
                            text = "Animation Speed",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AnimationSpeed.entries.forEach { speed ->
                                FilterChip(
                                    selected = settings.animationSpeed == speed,
                                    onClick = { onSelectSpeed(speed) },
                                    label = { Text(speed.label) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp),
                                )
                            }
                        }

                        SettingToggleRow(
                            title = "Auto-Play Single Legal Move",
                            subtitle = "Automatically move when all legal options share the same square",
                            checked = settings.autoPlaySingleMove,
                            onCheckedChange = onToggleAutoPlay,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Board Theme",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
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

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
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
    Surface(
        onClick = onSelect,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .semantics {
                role = Role.RadioButton
                contentDescription = "Board theme ${theme.displayName}${if (selected) ", selected" else ""}"
            },
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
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
                )
                Text(
                    text = theme.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) {
                Text(
                    text = "Active",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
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

        // Backdrop
        drawRoundRect(
            color = palette.backdropColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
        )

        // Yard block top-left
        drawRoundRect(
            color = LudoColor.GREEN.fillColor,
            topLeft = Offset(w * 0.10f, h * 0.10f),
            size = Size(w * 0.34f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.08f, h * 0.08f),
        )
        // Yard block bottom-right
        drawRoundRect(
            color = LudoColor.BLUE.fillColor,
            topLeft = Offset(w * 0.56f, h * 0.56f),
            size = Size(w * 0.34f, h * 0.34f),
            cornerRadius = CornerRadius(w * 0.08f, h * 0.08f),
        )

        // Optional wood bridge accent for Royal Courtyard
        palette.bridgeWoodColor?.let { bridgeColor ->
            drawRect(
                color = bridgeColor,
                topLeft = Offset(w * 0.42f, h * 0.22f),
                size = Size(w * 0.16f, h * 0.12f),
            )
        }

        // Checkered track tiles
        drawRoundRect(
            color = palette.trackTilePrimary,
            topLeft = Offset(w * 0.54f, h * 0.14f),
            size = Size(w * 0.28f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.06f, h * 0.06f),
        )
        drawRoundRect(
            color = palette.trackTileAlternate,
            topLeft = Offset(w * 0.16f, h * 0.54f),
            size = Size(w * 0.28f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.06f, h * 0.06f),
        )

        // Mini pawn circles
        val pawnRadius = w * 0.10f
        val pawnCenter = Offset(w * 0.68f, h * 0.28f)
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
