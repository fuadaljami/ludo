package ludo.app.data

import android.content.Context

/**
 * Process-wide singleton holder for Jetpack DataStore repositories so Activity recreation
 * (screen rotation, dark mode, font-scale changes) never creates duplicate DataStore instances
 * for the same file.
 */
object AppRepositories {
    @Volatile
    private var saveRepo: DataStoreGameSaveRepository? = null

    @Volatile
    private var settingsRepo: DataStoreSettingsRepository? = null

    fun saveRepository(context: Context): DataStoreGameSaveRepository =
        saveRepo ?: synchronized(this) {
            saveRepo ?: DataStoreGameSaveRepository.create(context.applicationContext).also {
                saveRepo = it
            }
        }

    fun settingsRepository(context: Context): DataStoreSettingsRepository =
        settingsRepo ?: synchronized(this) {
            settingsRepo ?: DataStoreSettingsRepository.create(context.applicationContext).also {
                settingsRepo = it
            }
        }
}
