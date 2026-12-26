package ephyra.shared.features.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.shared.core.Log
import ephyra.shared.settings.Settings
import ephyra.shared.settings.SettingsStore
import java.io.IOException
import kotlin.time.Duration
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val store: SettingsStore) : ViewModel() {
    /** Null until they are read */
    val settings: StateFlow<Settings?> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setSkipInterval(interval: Duration) = update { it.copy(skipInterval = interval) }

    fun setAutoplayEnabled(isEnabled: Boolean) = update { it.copy(isAutoplayEnabled = isEnabled) }

    /** The page shows it once it is saved. When that fails, nothing on the page changes */
    private fun update(update: (Settings) -> Settings) {
        viewModelScope.launch {
            try {
                store.update(update)
            } catch (error: IOException) {
                Log.warn("settings", "cannot be saved: $error")
            }
        }
    }
}
