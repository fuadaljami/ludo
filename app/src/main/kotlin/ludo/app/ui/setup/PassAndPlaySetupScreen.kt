package ludo.app.ui.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ludo.app.model.AvatarStyle
import ludo.app.model.BoardTheme
import ludo.app.model.LudoColor
import ludo.app.model.PlayerSetupConfig
import ludo.app.ui.board.BoardThemePalette
import ludo.app.ui.board.TokenMarkerSwatch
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

private val StringListSaver = listSaver<List<String>, String>(
    save = { it },
    restore = { it },
)

private val ColorListSaver = listSaver<List<LudoColor>, String>(
    save = { list -> list.map { it.name } },
    restore = { names -> names.map { LudoColor.valueOf(it) } },
)

@Composable
fun PassAndPlaySetupScreen(
    onBack: () -> Unit,
    onStartMatch: (List<PlayerSetupConfig>) -> Unit,
    modifier: Modifier = Modifier,
    boardTheme: BoardTheme = BoardTheme.ROYAL_COURTYARD,
    avatarStyle: AvatarStyle = AvatarStyle.MASCOTS,
) {
    val palette = remember(boardTheme) { BoardThemePalette.forTheme(boardTheme) }
    val playUiClick = LocalUiClickSound.current
    var playerCount by rememberSaveable { mutableIntStateOf(4) }
    var playerNames by rememberSaveable(stateSaver = StringListSaver) {
        mutableStateOf(listOf("", "", "", ""))
    }
    var playerColors by rememberSaveable(stateSaver = ColorListSaver) {
        mutableStateOf(LudoColor.entries.toList())
    }
    var editingSeat by rememberSaveable { mutableStateOf<Int?>(null) }

    fun selectColor(seat: Int, chosen: LudoColor) {
        if (playerColors[seat] == chosen) return
        val updated = playerColors.toMutableList()
        val otherSeat = updated.indexOf(chosen)
        if (otherSeat >= 0) {
            updated[otherSeat] = updated[seat]
        }
        updated[seat] = chosen
        playerColors = updated
    }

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
                        text = "Pass and Play Setup",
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
                            val configs = List(playerCount) { seat ->
                                val seatColor = playerColors[seat]
                                PlayerSetupConfig(
                                    name = playerNames[seat].trim().ifEmpty { seatColor.displayName },
                                    color = seatColor,
                                )
                            }
                            onStartMatch(configs)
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
                                selected = playerCount == count,
                                onClick = { playerCount = count },
                                label = "$count Players",
                                selectedColor = palette.primaryActionColor,
                                selectedTextColor = palette.onPrimaryActionText,
                                unselectedColor = palette.hudSurfaceColor,
                                unselectedTextColor = palette.hudPrimaryText,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    for (seat in 0 until playerCount) {
                        val assignedColor = playerColors[seat]
                        val displayName = playerNames[seat].trim().ifEmpty { assignedColor.displayName }
                        GamePanelCard(
                            palette = palette,
                            borderColor = assignedColor.fillColor,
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
                                        color = assignedColor,
                                        avatarStyle = avatarStyle,
                                        size = 34.dp,
                                    )
                                    Surface(
                                        onClick = {
                                            playUiClick()
                                            editingSeat = seat
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = assignedColor.tintColor.copy(alpha = 0.65f),
                                        border = BorderStroke(1.dp, assignedColor.fillColor.copy(alpha = 0.45f)),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = displayName,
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
                                        text = "P${seat + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.hudSecondaryText,
                                    )
                                }

                                // Single horizontal row of 4 color swatches (never wraps Blue alone)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    LudoColor.entries.forEach { colorOption ->
                                        SetupColorSwatchButton(
                                            colorOption = colorOption,
                                            selected = assignedColor == colorOption,
                                            contentDescriptionText = "Player ${seat + 1} color ${colorOption.displayName}",
                                            onClick = { selectColor(seat, colorOption) },
                                            modifier = Modifier.weight(1f),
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

    val seatToEdit = editingSeat
    if (seatToEdit != null) {
        NameEditDialog(
            title = "Player ${seatToEdit + 1} Name",
            initialValue = playerNames[seatToEdit],
            placeholder = playerColors[seatToEdit].displayName,
            onDismiss = { editingSeat = null },
            onConfirm = { newName ->
                val copy = playerNames.toMutableList()
                copy[seatToEdit] = newName.take(18)
                playerNames = copy
                editingSeat = null
            },
        )
    }
}

@Composable
internal fun SetupColorSwatchButton(
    colorOption: LudoColor,
    selected: Boolean,
    contentDescriptionText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    val playUiClick = LocalUiClickSound.current
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .background(if (selected) colorOption.tintColor else Color(0xFFF1F5F9))
            .border(
                BorderStroke(
                    width = if (selected) 2.4.dp else 1.dp,
                    color = if (selected) colorOption.fillColor else Color(0xFFCBD5E1),
                ),
                shape = shape,
            )
            .clickable {
                playUiClick()
                onClick()
            }
            .semantics {
                role = Role.RadioButton
                contentDescription = contentDescriptionText
            },
        contentAlignment = Alignment.Center,
    ) {
        TokenMarkerSwatch(color = colorOption, sizeDp = if (selected) 24 else 20)
    }
}

@Composable
internal fun NameEditDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var draft by rememberSaveable(title, initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(18) },
                singleLine = true,
                label = { Text("Name (optional)") },
                placeholder = { Text(placeholder) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(draft) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}
