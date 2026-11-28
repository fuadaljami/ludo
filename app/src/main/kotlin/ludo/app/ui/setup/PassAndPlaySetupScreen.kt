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
import ludo.app.model.LudoColor
import ludo.app.model.PlayerSetupConfig
import ludo.app.ui.board.TokenMarkerSwatch
import ludo.app.ui.board.VectorPawnEmblem

private val StringListSaver = listSaver<List<String>, String>(
    save = { it },
    restore = { it },
)

private val ColorListSaver = listSaver<List<LudoColor>, String>(
    save = { list -> list.map { it.name } },
    restore = { names -> names.map { LudoColor.valueOf(it) } },
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PassAndPlaySetupScreen(
    onBack: () -> Unit,
    onStartMatch: (List<PlayerSetupConfig>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var playerCount by rememberSaveable { mutableIntStateOf(4) }
    var playerNames by rememberSaveable(stateSaver = StringListSaver) {
        mutableStateOf(listOf("", "", "", ""))
    }
    var playerColors by rememberSaveable(stateSaver = ColorListSaver) {
        mutableStateOf(LudoColor.entries.toList())
    }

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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Pass and Play Setup") },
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
                    text = "Players (4-arm board)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    (2..4).forEach { count ->
                        FilterChip(
                            selected = playerCount == count,
                            onClick = { playerCount = count },
                            label = { Text("$count Players") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }

                for (seat in 0 until playerCount) {
                    val assignedColor = playerColors[seat]
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, assignedColor.fillColor),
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
                                VectorPawnEmblem(color = assignedColor, sizeDp = 30)
                                Text(
                                    text = "Player ${seat + 1}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = assignedColor.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            OutlinedTextField(
                                value = playerNames[seat],
                                onValueChange = { updated ->
                                    val copy = playerNames.toMutableList()
                                    copy[seat] = updated.take(18)
                                    playerNames = copy
                                },
                                singleLine = true,
                                label = { Text("Name (optional)") },
                                placeholder = { Text("Player ${seat + 1}") },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                LudoColor.entries.forEach { colorOption ->
                                    val isSelected = assignedColor == colorOption
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { selectColor(seat, colorOption) },
                                        leadingIcon = {
                                            TokenMarkerSwatch(color = colorOption, sizeDp = 18)
                                        },
                                        label = { Text(colorOption.displayName) },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .semantics {
                                                contentDescription =
                                                    "Player ${seat + 1} color ${colorOption.displayName}"
                                            },
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val configs = List(playerCount) { seat ->
                            PlayerSetupConfig(
                                name = playerNames[seat].trim().ifEmpty { "Player ${seat + 1}" },
                                color = playerColors[seat],
                            )
                        }
                        onStartMatch(configs)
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
