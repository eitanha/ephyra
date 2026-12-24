package ephyra.shared.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.ItemId
import ephyra.core.Mark
import ephyra.core.PlaybackTracks
import ephyra.shared.core.Library
import ephyra.shared.core.Log
import ephyra.shared.core.asUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The page of one item, and what the user chooses on it before they play it */
class DetailsViewModel(private val library: Library, private val id: ItemId) : ViewModel() {
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val choices = MutableStateFlow(Choices())

    val page = DetailsSource(library, id).page(choices).asUiState(viewModelScope, again)

    fun tryAgain() {
        again.tryEmit(Unit)
    }

    fun chooseSeason(season: ItemId) = choices.update { it.copy(season = season) }

    /** Another file has other tracks */
    fun chooseVersion(version: String) = choices.update { it.copy(version = version, tracks = null) }

    fun chooseTracks(tracks: PlaybackTracks) = choices.update { it.copy(tracks = tracks) }

    /** The page shows it once the server has it. When that fails, nothing on the page changes */
    fun mark(mark: Mark) {
        viewModelScope.launch {
            try {
                library.mark(id, mark)
            } catch (error: CoreException) {
                Log.warn("details", "cannot mark it: $error")
            }
        }
    }
}
