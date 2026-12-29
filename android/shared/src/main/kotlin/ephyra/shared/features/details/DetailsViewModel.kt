package ephyra.shared.features.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.ItemId
import ephyra.core.Mark
import ephyra.core.PlaybackSelection
import ephyra.shared.core.Library
import ephyra.shared.core.Log
import ephyra.shared.core.TrackChoice
import ephyra.shared.features.Retry
import ephyra.shared.features.awaitFirst
import ephyra.shared.features.stateInKeepingLast
import ephyra.shared.images.InitialImages
import ephyra.shared.images.load
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The page of one item, and what the user chooses on it before they play it. [initialImages] is what its loading screen waits for */
class DetailsViewModel(
    private val library: Library,
    private val itemId: ItemId,
    private val retry: Retry,
    initialImages: (DetailsPage) -> InitialImages,
) : ViewModel() {
    private val selected = MutableStateFlow(DetailsSelection())

    val page = DetailsLoader(library, itemId).page(selected)
        .awaitFirst { it.map(initialImages).load() }
        .stateInKeepingLast(viewModelScope, retry.requests)

    init {
        viewModelScope.launch { library.trackChoices.collect(::follow) }
    }

    fun retry() = retry.request()

    fun selectSeason(seasonId: ItemId) = selected.update { it.copy(seasonId = seasonId) }

    /** Another file has other tracks */
    fun selectVersion(versionId: String) = selected.update { it.copy(versionId = versionId, audio = null, subtitles = null) }

    /** In an episode it is also remembered for the whole series */
    fun select(selection: PlaybackSelection) {
        selected.update { it.with(selection) }

        val page = page.value.value ?: return
        val version = page.media?.version ?: return
        rememberTrack(TrackChoice(page.details.item, version.id, selection))
    }

    /** What the user chooses later counts, also when that is in the player while this page is behind it */
    private fun follow(choice: TrackChoice) {
        val page = page.value.value ?: return
        val item = page.details.item

        val isThisFile = choice.item.id == item.id && choice.versionId == page.media?.version?.id
        val isSameSeries = item.seriesId != null && choice.item.seriesId == item.seriesId
        when {
            isThisFile -> selected.update { it.with(choice.selection) }
            isSameSeries -> selected.update { it.without(choice.selection) } // The new defaults have it
        }
    }

    /** When that fails, the choice still holds for this page */
    private fun rememberTrack(choice: TrackChoice) {
        viewModelScope.launch {
            try {
                library.chooseTrack(choice)
            } catch (error: CoreException) {
                Log.warn("details", "cannot remember the track: $error")
            }
        }
    }

    /** The page shows it once the server has it. When that fails, nothing on the page changes */
    fun mark(mark: Mark) {
        viewModelScope.launch {
            try {
                library.mark(itemId, mark)
            } catch (error: CoreException) {
                Log.warn("details", "cannot mark it: $error")
            }
        }
    }
}
