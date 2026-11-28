package ludo.app.ui.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ludo.app.model.BotDifficulty
import ludo.app.model.LudoColor
import ludo.app.model.PlayerController
import ludo.app.model.PlayerSetupConfig
import ludo.app.ui.board.TokenMarkerSwatch
import ludo.app.ui.board.VectorPawnEmblem

private val DifficultyListSaver = listSaver<List<BotDifficulty>, String>(
    save = { list -> list.map { it.name } },
    restore = { names -> names.map { BotDifficulty.valueOf(it) } },
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VsBotsSetupScreen(
    onBack: () -> Unit,
    onStartMatch: (List<PlayerSetupConfig>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var totalPlayers by rememberSaveable { mutableIntStateOf(4) }
    var humanName by rememberSaveable { mutableStateOf("") }
    var humanColor by rememberSaveable { mutableStateOf(LudoColor.RED) }
    var botDifficulties by rememberSaveable(stateSaver = DifficultyListSaver) {
        mutableStateOf(listOf(BotDifficulty.MEDIUM, BotDifficulty.MEDIUM, BotDifficulty.MEDIUM))
    }

    val botColors = LudoColor.entries.filter { it != humanColor }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Play vs Bots Setup") },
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Total Players (4-arm board)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    (2..4).forEach { count ->
                        FilterChip(
                            selected = totalPlayers == count,
                            onClick = { totalPlayers = count },
                            label = { Text("$count Players") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }

                // Human seat card (Seat 0)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, humanColor.fillColor),
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            VectorPawnEmblem(color = humanColor, sizeDp = 30)
                            Text(
                                text = "You (Human)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = humanColor.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        OutlinedTextField(
                            value = humanName,
                            onValueChange = { humanName = it.take(18) },
                            singleLine = true,
                            label = { Text("Your name (optional)") },
                            placeholder = { Text("You") },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LudoColor.entries.forEach { colorOption ->
                                FilterChip(
                                    selected = humanColor == colorOption,
                                    onClick = { humanColor = colorOption },
                                    leadingIcon = {
                                        TokenMarkerSwatch(color = colorOption, sizeDp = 18)
                                    },
                                    label = { Text(colorOption.displayName) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .semantics {
                                            contentDescription = "Your color ${colorOption.displayName}"
                                        },
                                )
                            }
                        }
                    }
                }

                // Bot cards (Seats 1 .. totalPlayers - 1)
                for (botIndex in 0 until (totalPlayers - 1)) {
                    val botColor = botColors[botIndex]
                    val difficulty = botDifficulties[botIndex]
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, botColor.fillColor),
                        tonalElevation = 1.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                VectorPawnEmblem(color = botColor, sizeDp = 30)
                                Text(
                                    text = "Bot ${botIndex + 1}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = botColor.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                BotDifficulty.entries.forEach { option ->
                                    FilterChip(
                                        selected = difficulty == option,
                                        onClick = {
                                            val updated = botDifficulties.toMutableList()
                                            updated[botIndex] = option
                                            botDifficulties = updated
                                        },
                                        label = { Text(option.label) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .semantics {
                                                contentDescription = "Bot ${botIndex + 1} difficulty ${option.label}"
                                            },
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val players = buildList {
                            add(
                                PlayerSetupConfig(
                                    name = humanName.trim().ifEmpty { "You" },
                                    color = humanColor,
                                    controller = PlayerController.Human,
                                ),
                            )
                            for (botIndex in 0 until (totalPlayers - 1)) {
                                val diff = botDifficulties[botIndex]
                                add(
                                    PlayerSetupConfig(
                                        name = "Bot ${botIndex + 1}",
                                        color = botColors[botIndex],
                                        controller = PlayerController.Bot(diff),
                                    ),
                                )
                            }
                        }
                        onStartMatch(players)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp),
                ) {
                    Text(
                        text = "Start Match",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
