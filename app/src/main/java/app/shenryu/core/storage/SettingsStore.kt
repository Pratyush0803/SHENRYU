package app.shenryu.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.shenryu.core.network.NetworkDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "shenryu_settings")

class SettingsStore(
    private val context: Context,
    private val json: Json = NetworkDefaults.json,
) {
    private val uiKey = stringPreferencesKey("ui_settings")
    private val playerKey = stringPreferencesKey("player_settings")
    private val readerKey = stringPreferencesKey("reader_settings")
    private val novelReaderKey = stringPreferencesKey("novel_reader_settings")
    private val generalKey = stringPreferencesKey("general_settings")
    private val themeCachePrefs by lazy {
        context.getSharedPreferences("shenryu_theme_cache", Context.MODE_PRIVATE)
    }

    fun getCachedDarkMode(): Boolean? = when (themeCachePrefs.getString("dark_mode", "light")) {
        "dark" -> true
        "system" -> null
        else -> false
    }

    private fun cacheDarkMode(mode: Boolean?) {
        val raw = when (mode) {
            true -> "dark"
            false -> "light"
            null -> "system"
        }
        themeCachePrefs.edit().putString("dark_mode", raw).apply()
    }

    fun hasPromptedNotifications(): Boolean =
        themeCachePrefs.getBoolean("notifications_prompted", false)

    fun markNotificationsPrompted() {
        themeCachePrefs.edit().putBoolean("notifications_prompted", true).apply()
    }

    val uiSettings: Flow<UiSettings> = decodeFlow(uiKey, UiSettings())
    val playerSettings: Flow<PlayerSettings> = decodeFlow(playerKey, PlayerSettings())
    val readerSettings: Flow<ReaderSettings> = decodeFlow(readerKey, ReaderSettings())
    val novelReaderSettings: Flow<NovelReaderSettings> = decodeFlow(novelReaderKey, NovelReaderSettings())
    val generalSettings: Flow<AppGeneralSettings> = decodeFlow(generalKey, AppGeneralSettings())

    suspend fun getUiSettings(): UiSettings = uiSettings.first()
    suspend fun getPlayerSettings(): PlayerSettings = playerSettings.first()
    suspend fun getReaderSettings(): ReaderSettings = readerSettings.first()
    suspend fun getNovelReaderSettings(): NovelReaderSettings = novelReaderSettings.first()
    suspend fun getGeneralSettings(): AppGeneralSettings = generalSettings.first()

    suspend fun updateUiSettings(transform: (UiSettings) -> UiSettings) {
        var updatedDarkMode: Boolean? = false
        updateValue(uiKey, UiSettings()) { current ->
            transform(current).also { updatedDarkMode = it.darkMode }
        }
        cacheDarkMode(updatedDarkMode)
    }

    suspend fun updatePlayerSettings(transform: (PlayerSettings) -> PlayerSettings) =
        updateValue(playerKey, PlayerSettings(), transform)

    suspend fun updateReaderSettings(transform: (ReaderSettings) -> ReaderSettings) =
        updateValue(readerKey, ReaderSettings(), transform)

    suspend fun updateNovelReaderSettings(transform: (NovelReaderSettings) -> NovelReaderSettings) =
        updateValue(novelReaderKey, NovelReaderSettings(), transform)

    suspend fun updateGeneralSettings(transform: (AppGeneralSettings) -> AppGeneralSettings) =
        updateValue(generalKey, AppGeneralSettings(), transform)

    private inline fun <reified T> decodeFlow(key: Preferences.Key<String>, default: T): Flow<T> =
        context.settingsDataStore.data.map { prefs ->
            val raw = prefs[key] ?: return@map default
            runCatching { json.decodeFromString<T>(raw) }.getOrDefault(default)
        }

    private suspend inline fun <reified T> updateValue(
        key: Preferences.Key<String>,
        default: T,
        crossinline transform: (T) -> T,
    ) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[key]?.let {
                runCatching { json.decodeFromString<T>(it) }.getOrNull()
            } ?: default
            prefs[key] = json.encodeToString(transform(current))
        }
    }
}
