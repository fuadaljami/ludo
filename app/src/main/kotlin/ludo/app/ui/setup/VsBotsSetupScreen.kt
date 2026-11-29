package ludo.app.ui.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ludo.app.model.AvatarStyle
import ludo.app.model.BoardTheme
import ludo.app.model.BotDifficulty
import ludo.app.model.LudoColor
import ludo.app.model.PlayerController
import ludo.app.model.PlayerSetupConfig
import ludo.app.ui.board.BoardThemePalette
import ludo.app.ui.components.BackArrowIcon
import ludo.app.ui.components.EditPencilIcon
import ludo.app.ui.components.Game3DButton
import ludo.app.ui.components.Game3DChoiceChip
import ludo.app.ui.components.Game3DIconButton
import ludo.app.ui.components.GamePanelCard
import ludo.app.ui.components.LocalUiClickSound
import ludo.app.ui.components.PlayTriangleIcon
import ludo.app.ui.components.PlayerAvatarMedallion
import ludo.app.ui.components.ThemedAppBackdrop

private val DifficultyListSaver = listSaver<List<BotDifficulty>, String>(
    save = { list -> list.map { it.name } },
    restore = { names -> names.map { BotDifficulty.valueOf(it) } },
)

@Composable
fun VsBotsSetupScreen(
    onBack: () -> Unit,
    onStartMatch: (List<PlayerSetupConfig>) -> Unit,
    modifier: Modifier = Modifier,
    boardTheme: BoardTheme = BoardTheme.ROYAL_COURTYARD,
    avatarStyle: AvatarStyle = AvatarStyle.MASCOTS,
) {
    val palette = remember(boardTheme) { BoardThemePalette.forTheme(boardTheme) }
    val playUiClick = LocalUiClickSound.current
    var totalPlayers by rememberSaveable { mutableIntStateOf(4) }
    var humanName by rememberSaveable { mutableStateOf("") }
    var humanColor by rememberSaveable { mutableStateOf(LudoColor.RED) }
    var botDifficulties by rememberSaveable(stateSaver = DifficultyListSaver) {
        mutableStateOf(listOf(BotDifficulty.MEDIUM, BotDifficulty.MEDIUM, BotDifficulty.MEDIUM))
    }
    var editingHumanName by rememberSaveable { mutableStateOf(false) }

    val botColors = LudoColor.entries.filter { it != humanColor }
    val displayHumanName = humanName.trim().ifEmpty { "You" }

    ThemedAppBackdrop(palette = palette, modifier = modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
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
                        text = "Play vs AI Setup",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.onBackdropTextPrimary,
                    )
                }
            },
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Game3DButton(
                        onClick = {
                            val players = buildList {
                                add(
                                    PlayerSetupConfig(
                                        name = displayHumanName,
                                        color = humanColor,
                                        controller = PlayerController.Human,
                                    ),
                                )
                                for (botIndex in 0 until (totalPlayers - 1)) {
                                    val diff = botDifficulties[botIndex]
                                    val botColor = botColors[botIndex]
                                    add(
                                        PlayerSetupConfig(
                                            name = botColor.displayName,
                                            color = botColor,
                                            controller = PlayerController.Bot(diff),
                                        ),
                                    )
                                }
                            }
                            onStartMatch(players)
                        },
                        containerColor = palette.primaryActionColor,
                        contentColor = palette.onPrimaryActionText,
                        lipColor = palette.primaryActionLipColor,
                        borderColor = palette.primaryActionLipColor,
                        minHeight = 54.dp,
                        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                    ) {
                        PlayTriangleIcon(tint = palette.onPrimaryActionText, size = 20.dp)
                        Text(
                            text = "Start Match",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.onPrimaryActionText,
                        )
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        (2..4).forEach { count ->
                            Game3DChoiceChip(
                                selected = totalPlayers == count,
                                onClick = { totalPlayers = count },
                                label = "$count Players",
                                selectedColor = palette.primaryActionColor,
                                selectedTextColor = palette.onPrimaryActionText,
                                unselectedColor = palette.hudSurfaceColor,
                                unselectedTextColor = palette.hudPrimaryText,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Human seat card (Seat 0)
                    GamePanelCard(
                        palette = palette,
                        borderColor = humanColor.fillColor,
                        cornerRadius = 16.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PlayerAvatarMedallion(
                                    color = humanColor,
                                    avatarStyle = avatarStyle,
                                    size = 34.dp,
                                )
                                Surface(
                                    onClick = {
                                        playUiClick()
                                        editingHumanName = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = humanColor.tintColor.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, humanColor.fillColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = if (humanName.isBlank()) "You (Human)" else displayHumanName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1A1C1E),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        EditPencilIcon(tint = Color(0xFF474C52), size = 14.dp)
                                    }
                                }
                                Text(
                                    text = humanColor.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.hudSecondaryText,
                                )
                            }

                            // All 4 color swatches on one horizontal row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LudoColor.entries.forEach { colorOption ->
                                    SetupColorSwatchButton(
                                        colorOption = colorOption,
                                        selected = humanColor == colorOption,
                                        contentDescriptionText = "Your color ${colorOption.displayName}",
                                        onClick = { humanColor = colorOption },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    // Bot cards (Seats 1 .. totalPlayers - 1)
                    for (botIndex in 0 until (totalPlayers - 1)) {
                        val botColor = botColors[botIndex]
                        val difficulty = botDifficulties[botIndex]
                        GamePanelCard(
                            palette = palette,
                            borderColor = botColor.fillColor,
                            cornerRadius = 16.dp,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    PlayerAvatarMedallion(
                                        color = botColor,
                                        avatarStyle = avatarStyle,
                                        size = 32.dp,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = botColor.fillColor.copy(alpha = 0.16f),
                                    ) {
                                        Text(
                                            text = difficulty.shortLabel.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = palette.hudPrimaryText,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        text = botColor.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.hudPrimaryText,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "AI",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.hudSecondaryText,
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    BotDifficulty.entries.forEach { option ->
                                        Game3DChoiceChip(
                                            selected = difficulty == option,
                                            onClick = {
                                                val updated = botDifficulties.toMutableList()
                                                updated[botIndex] = option
                                                botDifficulties = updated
                                            },
                                            label = option.shortLabel,
                                            selectedColor = botColor.fillColor,
                                            selectedTextColor = botColor.onFillColor,
                                            unselectedColor = Color(0xFFF1F5F9),
                                            unselectedTextColor = Color(0xFF1E293B),
                                            modifier = Modifier
                                                .weight(1f)
                                                .semantics {
                                                    contentDescription = "Bot ${botIndex + 1} difficulty ${option.label}"
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingHumanName) {
        NameEditDialog(
            title = "Your Name",
            initialValue = humanName,
            placeholder = "You",
            onDismiss = { editingHumanName = false },
            onConfirm = { newName ->
                humanName = newName.take(18)
                editingHumanName = false
            },
        )
    }
}
