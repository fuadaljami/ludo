package ludo.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import ludo.app.data.AppRepositories
import ludo.app.ui.theme.LudoTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val saveRepository = AppRepositories.saveRepository(applicationContext)
    val settingsRepository = AppRepositories.settingsRepository(applicationContext)

    enableEdgeToEdge()
    setContent {
      LudoTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          MainNavigation(
            saveRepository = saveRepository,
            settingsRepository = settingsRepository,
          )
        }
      }
    }
  }
}
