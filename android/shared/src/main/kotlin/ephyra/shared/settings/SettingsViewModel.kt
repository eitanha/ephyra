package ephyra.shared.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.shared.core.Log
import java.io.IOException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val store: SettingsStore) : ViewModel() {
    /** Null until they are read */
    val settings: StateFlow<Settings?> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun chooseSkip(seconds: Int) = change { it.copy(skipSeconds = seconds) }

    fun choosePlayNext(on: Boolean) = change { it.copy(playNext = on) }

    /** The page shows it once it is saved. When that fails, nothing on the page changes */
    private fun change(change: (Settings) -> Settings) {
        viewModelScope.launch {
            try {
                store.change(change)
            } catch (problem: IOException) {
                Log.warn("settings", "cannot be saved: $problem")
            }
        }
    }
}
