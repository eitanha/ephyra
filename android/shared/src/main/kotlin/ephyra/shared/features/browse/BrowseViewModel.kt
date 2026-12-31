package ephyra.shared.features.browse

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.core.Library
import ephyra.shared.features.PaginatedItems
import ephyra.shared.features.Retry
import ephyra.shared.features.stateInKeepingLast
import ephyra.shared.features.toUiStates
import ephyra.shared.images.InitialImages
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private const val GENRE = "genre"
private const val SORT = "sort"

/** What the user picked on Movies or TV Shows. Without a [genre] it is all of them */
data class BrowseFilter(val genre: String? = null, val sort: Sort = Sort.NAME) {
    /** For what is saved with it. Its hash is of no use there: it has an enum in it, whose hash is another one in each process */
    val key get() = "$sort $genre"
}

/**
 * Everything of one [kind]. What the user picked is also kept while Android has the app closed. [initialImages] is what its loading screen
 * waits for
 */
class BrowseViewModel(
    private val library: Library,
    private val kind: Kind,
    private val savedState: SavedStateHandle,
    private val retry: Retry,
    private val initialImages: (List<Item>, Sort) -> InitialImages,
) : ViewModel() {
    private val itemsByFilter = mutableMapOf<BrowseFilter, PaginatedItems>()

    val genres = library.genres(kind).toUiStates().stateInKeepingLast(viewModelScope, retry.requests)

    val filter: StateFlow<BrowseFilter> =
        combine(savedState.getStateFlow<String?>(GENRE, null), savedState.getStateFlow(SORT, Sort.NAME), ::BrowseFilter)
            .stateIn(viewModelScope, SharingStarted.Eagerly, BrowseFilter(savedState[GENRE], savedState[SORT] ?: Sort.NAME))

    /** The same list each time, so going back to a genre shows it at once */
    fun items(filter: BrowseFilter) = itemsByFilter.getOrPut(filter) {
        val itemFilter = Filter(kinds = listOf(kind), genre = filter.genre, sort = filter.sort)
        PaginatedItems(library, itemFilter, viewModelScope, retry) { initialImages(it, filter.sort) }
    }

    /** Null is all of them */
    fun selectGenre(genre: String?) {
        savedState[GENRE] = genre
    }

    fun selectSort(sort: Sort) {
        savedState[SORT] = sort
    }
}
