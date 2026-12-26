package ephyra.shared.features.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Filter
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.core.Library
import ephyra.shared.features.PaginatedItems
import ephyra.shared.features.Retry
import ephyra.shared.features.UiState
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** How long the user has to stop typing before the search starts. Provisional */
private val TYPING_DELAY = 300.milliseconds

/** The page has the list by then, and goes on with its first answer. Without this it would ask again at once */
private val SUBSCRIBE_TIMEOUT = 1.seconds

/** What was found for a [query]. [items] has the answer already, or the problem */
class SearchResults(val query: String, val items: PaginatedItems)

/** The movies and series whose names have what the user types */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(private val library: Library, private val retry: Retry) : ViewModel() {
    private val query = MutableStateFlow("")

    /** Null until the user types something. What was found before stays until there is an answer for the new text */
    val results: StateFlow<SearchResults?> = query
        .debounce { if (it.isEmpty()) 0.milliseconds else TYPING_DELAY }
        .transformLatest { if (it.isEmpty()) emit(null) else load(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun search(text: String) {
        query.value = text.trim()
    }

    /** The list lives until the text changes */
    private suspend fun FlowCollector<SearchResults?>.load(query: String): Unit = coroutineScope {
        val filter = Filter(kinds = listOf(Kind.MOVIE, Kind.SERIES), search = query, sort = Sort.NAME)
        val items = PaginatedItems(library, filter, this, retry)

        val first = items.items.launchIn(this)
        items.items.first { it != UiState<Nothing>() }
        emit(SearchResults(query, items))

        delay(SUBSCRIBE_TIMEOUT)
        first.cancel() // From here on it only loads while its page shows
        awaitCancellation()
    }
}
