package ephyra.shared.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import ephyra.shared.core.Log
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** What the user can set about the app, on this device and for everyone who uses it */
data class Settings(
    /** How far one skip goes in the player, back and forward */
    val skipInterval: Duration = 10.seconds,
    /** Whether the next episode starts by itself when one ends */
    val isAutoplayEnabled: Boolean = true,
)

/** Keeps the [Settings] when the app closes. Without its [file] they are those of a new app */
class SettingsStore(private val file: DataStore<Preferences>) {
    val settings: Flow<Settings> = file.data
        .catch { error ->
            if (error !is IOException) throw error
            Log.warn("settings", "cannot be read: $error")
            emit(emptyPreferences())
        }
        .map { it.settings() }

    @Throws(IOException::class)
    suspend fun update(transform: (Settings) -> Settings) {
        file.edit { saved ->
            val new = transform(saved.settings())
            saved[SKIP_INTERVAL] = new.skipInterval.inWholeSeconds.toInt()
            saved[AUTOPLAY_ENABLED] = new.isAutoplayEnabled
        }
    }
}

/** In seconds */
private val SKIP_INTERVAL = intPreferencesKey("skip seconds")
private val AUTOPLAY_ENABLED = booleanPreferencesKey("play next")

private fun Preferences.settings(): Settings {
    val new = Settings()
    return Settings(this[SKIP_INTERVAL]?.seconds ?: new.skipInterval, this[AUTOPLAY_ENABLED] ?: new.isAutoplayEnabled)
}
