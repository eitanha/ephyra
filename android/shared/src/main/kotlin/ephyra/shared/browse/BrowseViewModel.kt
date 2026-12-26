package ephyra.shared.browse

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.core.Library
import ephyra.shared.core.Retry
import ephyra.shared.core.asUiState
import ephyra.shared.images.InitialImages
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private const val GENRE = "genre"
private const val SORT = "sort"

/** What the user picked on Movies or TV Shows. Without a [genre] it is all of them */
data class Browsing(val genre: String? = null, val sort: Sort = Sort.NAME) {
    /** For what is saved with it. Its hash is of no use there: it has an enum in it, whose hash is another one in each process */
    val name get() = "$sort $genre"
}

/**
 * Everything of one [kind]. What the user picked is also kept while Android has the app closed. [firstScreen] is what its loading screen
 * waits for
 */
class BrowseViewModel(
    private val library: Library,
    private val kind: Kind,
    private val saved: SavedStateHandle,
    private val retry: Retry,
    private val firstScreen: (List<Item>, Sort) -> InitialImages,
) : ViewModel() {
    private val lists = mutableMapOf<Browsing, GrowingList>()

    val genres = library.genres(kind).asUiState(viewModelScope, retry.pressed)

    val browsing: StateFlow<Browsing> =
        combine(saved.getStateFlow<String?>(GENRE, null), saved.getStateFlow(SORT, Sort.NAME), ::Browsing)
            .stateIn(viewModelScope, SharingStarted.Eagerly, Browsing(saved[GENRE], saved[SORT] ?: Sort.NAME))

    /** The same list each time, so going back to a genre shows it at once */
    fun list(of: Browsing) = lists.getOrPut(of) {
        val filter = Filter(kinds = listOf(kind), genre = of.genre, sort = of.sort)
        GrowingList(library, filter, viewModelScope, retry) { firstScreen(it, of.sort) }
    }

    /** Null is all of them */
    fun chooseGenre(genre: String?) {
        saved[GENRE] = genre
    }

    fun chooseSort(sort: Sort) {
        saved[SORT] = sort
    }
}
