package ephyra.shared.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.ItemId
import ephyra.core.Mark
import ephyra.core.PlaybackSelection
import ephyra.shared.core.Library
import ephyra.shared.core.Log
import ephyra.shared.core.Retry
import ephyra.shared.core.keepLast
import ephyra.shared.core.waitFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The page of one item, and what the user chooses on it before they play it. [load] loads the pictures of its first screen */
class DetailsViewModel(
    private val library: Library,
    private val id: ItemId,
    private val retry: Retry,
    load: suspend (DetailsPage) -> Unit,
) : ViewModel() {
    private val choices = MutableStateFlow(Choices())

    val page = DetailsSource(library, id).page(choices).waitFor(load).keepLast(viewModelScope, retry.pressed)

    fun tryAgain() = retry.press()

    fun chooseSeason(season: ItemId) = choices.update { it.copy(season = season) }

    /** Another file has other tracks */
    fun chooseVersion(version: String) = choices.update { it.copy(version = version, audio = null, subtitles = null) }

    fun select(selection: PlaybackSelection) = choices.update {
        when (selection) {
            is PlaybackSelection.Audio -> it.copy(audio = selection)
            is PlaybackSelection.Subtitles -> it.copy(subtitles = selection)
        }
    }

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
