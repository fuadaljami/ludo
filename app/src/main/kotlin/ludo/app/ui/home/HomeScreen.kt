package ludo.app.ui.home

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import ludo.app.model.BoardTheme
import ludo.app.ui.board.BoardThemePalette
import ludo.app.ui.components.BotRobotIcon
import ludo.app.ui.components.Game3DButton
import ludo.app.ui.components.HomeHeroCrest
import ludo.app.ui.components.PassAndPlayIcon
import ludo.app.ui.components.PlayTriangleIcon
import ludo.app.ui.components.SettingsGearIcon
import ludo.app.ui.components.ThemedAppBackdrop

@Composable
fun HomeScreen(
    hasResumableSave: Boolean,
    noticeMessage: String?,
    onDismissNotice: () -> Unit,
    onPassAndPlayClick: () -> Unit,
    onPlayVsBotsClick: () -> Unit,
    onResumeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    boardTheme: BoardTheme = BoardTheme.ROYAL_COURTYARD,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val palette = remember(boardTheme) { BoardThemePalette.forTheme(boardTheme) }
    val context = LocalContext.current
    var reduceMotion by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        val scale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        reduceMotion = scale == 0f
    }

    LaunchedEffect(noticeMessage) {
        if (!noticeMessage.isNullOrBlank()) {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(noticeMessage)
            onDismissNotice()
        }
    }

    ThemedAppBackdrop(palette = palette, modifier = modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 420.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.28f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            HomeHeroCrest(width = 230.dp, height = 110.dp)
                            Text(
                                text = "Ludo",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontSize = 46.sp,
                                    letterSpacing = 1.sp,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.45f),
                                        offset = Offset(0f, 4f),
                                        blurRadius = 6f,
                                    ),
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = palette.onBackdropTextPrimary,
                            )
                            Text(
                                text = "Offline, fair dice, classic 4-arm board",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = palette.onBackdropTextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Game3DButton(
                        onClick = onPassAndPlayClick,
                        containerColor = Color(0xFF15803D),
                        contentColor = Color.White,
                        lipColor = Color(0xFF14532D),
                        borderColor = Color(0xFF052E16),
                        reduceMotion = reduceMotion,
                        minHeight = 62.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        PassAndPlayIcon(tint = Color.White, size = 30.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pass and Play",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "2 to 4 players on one device",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFDCFCE7),
                            )
                        }
                    }

                    Game3DButton(
                        onClick = onPlayVsBotsClick,
                        containerColor = Color(0xFF0369A1),
                        contentColor = Color.White,
                        lipColor = Color(0xFF0C4A6E),
                        borderColor = Color(0xFF082F49),
                        reduceMotion = reduceMotion,
                        minHeight = 62.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        BotRobotIcon(tint = Color.White, size = 30.dp, eyeCutoutColor = Color(0xFF0C4A6E))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Play vs Bots",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "2 to 4 players • Easy, Medium, Hard",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFE0F2FE),
                            )
                        }
                    }

                    Game3DButton(
                        onClick = onResumeClick,
                        enabled = hasResumableSave,
                        containerColor = Color(0xFFF59E0B),
                        contentColor = Color(0xFF1A1200),
                        lipColor = Color(0xFFB45309),
                        borderColor = Color(0xFF78350F),
                        reduceMotion = reduceMotion,
                        minHeight = 58.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        PlayTriangleIcon(
                            tint = if (hasResumableSave) Color(0xFF1A1200) else Color(0xFF475569),
                            size = 26.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Resume Match",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (hasResumableSave) Color(0xFF1A1200) else Color(0xFF334155),
                            )
                            Text(
                                text = if (hasResumableSave) {
                                    "Continue your saved match"
                                } else {
                                    "No active match saved"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasResumableSave) Color(0xFF451A03) else Color(0xFF475569),
                            )
                        }
                    }

                    Game3DButton(
                        onClick = onSettingsClick,
                        containerColor = palette.hudSurfaceColor,
                        contentColor = palette.hudPrimaryText,
                        lipColor = palette.hudSurfaceLipColor,
                        borderColor = palette.hudSurfaceBorderColor,
                        reduceMotion = reduceMotion,
                        minHeight = 56.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SettingsGearIcon(tint = palette.hudPrimaryText, size = 26.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.hudPrimaryText,
                            )
                            Text(
                                text = "Sound, haptics, speed & board theme",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.hudSecondaryText,
                            )
                        }
                    }
                }
            }
        }
    }
}
