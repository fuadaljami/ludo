package ludo.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ludo.app.model.AnimationSpeed
import ludo.app.model.AppSettings
import ludo.app.model.AvatarStyle
import ludo.app.model.BoardTheme
import okio.FileSystem
import okio.Path.Companion.toPath

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setSoundEnabled(enabled: Boolean)
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setAnimationSpeed(speed: AnimationSpeed)
    suspend fun setAutoPlaySingleMove(enabled: Boolean)
    suspend fun setBoardTheme(theme: BoardTheme)
    suspend fun setAvatarStyle(style: AvatarStyle)
}

/**
 * Preferences DataStore-backed [SettingsRepository] configured with [ReplaceFileCorruptionHandler]
 * that silently falls back to default [AppSettings].
 */
class DataStoreSettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            soundEnabled = prefs[KEY_SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            animationSpeed = prefs[KEY_ANIMATION_SPEED]?.let { raw ->
                runCatching { AnimationSpeed.valueOf(raw) }.getOrNull()
            } ?: AnimationSpeed.NORMAL,
            autoPlaySingleMove = prefs[KEY_AUTO_PLAY_SINGLE_MOVE] ?: true,
            boardTheme = prefs[KEY_BOARD_THEME]?.let { raw ->
                runCatching { BoardTheme.valueOf(raw) }.getOrNull()
            } ?: BoardTheme.ROYAL_COURTYARD,
            avatarStyle = prefs[KEY_AVATAR_STYLE]?.let { raw ->
                runCatching { AvatarStyle.valueOf(raw) }.getOrNull()
            } ?: AvatarStyle.MASCOTS,
        )
    }

    override suspend fun setSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_SOUND_ENABLED] = enabled }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setAnimationSpeed(speed: AnimationSpeed) {
        dataStore.edit { it[KEY_ANIMATION_SPEED] = speed.name }
    }

    override suspend fun setAutoPlaySingleMove(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_PLAY_SINGLE_MOVE] = enabled }
    }

    override suspend fun setBoardTheme(theme: BoardTheme) {
        dataStore.edit { it[KEY_BOARD_THEME] = theme.name }
    }

    override suspend fun setAvatarStyle(style: AvatarStyle) {
        dataStore.edit { it[KEY_AVATAR_STYLE] = style.name }
    }

    companion object {
        const val SETTINGS_FILE_NAME = "ludo_settings.preferences_pb"

        private val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        private val KEY_AUTO_PLAY_SINGLE_MOVE = booleanPreferencesKey("auto_play_single_move")
        private val KEY_BOARD_THEME = stringPreferencesKey("board_theme")
        private val KEY_AVATAR_STYLE = stringPreferencesKey("avatar_style")

        fun create(
            produceFile: () -> File,
            scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        ): DataStoreSettingsRepository {
            val dataStore = PreferenceDataStoreFactory.create(
                storage = OkioStorage(
                    fileSystem = FileSystem.SYSTEM,
                    serializer = PreferencesSerializer,
                    producePath = { produceFile().absolutePath.toPath() },
                ),
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
            )
            return DataStoreSettingsRepository(dataStore)
        }

        fun create(context: Context): DataStoreSettingsRepository =
            create(
                produceFile = {
                    context.applicationContext.preferencesDataStoreFile(SETTINGS_FILE_NAME)
                },
            )
    }
}

/**
 * Lightweight in-memory [SettingsRepository] useful for previews and unit tests.
 */
class InMemorySettingsRepository(
    initial: AppSettings = AppSettings(),
) : SettingsRepository {
    private val _settings = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = _settings.asStateFlow()

    override suspend fun setSoundEnabled(enabled: Boolean) {
        _settings.update { it.copy(soundEnabled = enabled) }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        _settings.update { it.copy(hapticsEnabled = enabled) }
    }

    override suspend fun setAnimationSpeed(speed: AnimationSpeed) {
        _settings.update { it.copy(animationSpeed = speed) }
    }

    override suspend fun setAutoPlaySingleMove(enabled: Boolean) {
        _settings.update { it.copy(autoPlaySingleMove = enabled) }
    }

    override suspend fun setBoardTheme(theme: BoardTheme) {
        _settings.update { it.copy(boardTheme = theme) }
    }

    override suspend fun setAvatarStyle(style: AvatarStyle) {
        _settings.update { it.copy(avatarStyle = style) }
    }
}
