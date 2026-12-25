package ephyra.shared.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Filter
import ephyra.core.Kind
import ephyra.core.Sort
import ephyra.shared.browse.GrowingList
import ephyra.shared.core.Library
import ephyra.shared.core.Retry
import ephyra.shared.core.UiState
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
private val PAUSE = 300.milliseconds

/** The page has the list by then, and goes on with its first answer. Without this it would ask again at once */
private val UNTIL_SHOWN = 1.seconds

/** What was found for a [text]. [list] has the answer already, or the problem */
class Found(val text: String, val list: GrowingList)

/** The movies and series whose names have what the user types */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(private val library: Library, private val retry: Retry) : ViewModel() {
    private val typed = MutableStateFlow("")

    /** Null until the user types something. What was found before stays until there is an answer for the new text */
    val found: StateFlow<Found?> = typed
        .debounce { if (it.isEmpty()) 0.milliseconds else PAUSE }
        .transformLatest { if (it.isEmpty()) emit(null) else find(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun type(text: String) {
        typed.value = text.trim()
    }

    /** The list lives until the text changes */
    private suspend fun FlowCollector<Found?>.find(text: String): Unit = coroutineScope {
        val filter = Filter(kinds = listOf(Kind.MOVIE, Kind.SERIES), search = text, sort = Sort.NAME)
        val list = GrowingList(library, filter, this, retry)

        val first = list.items.launchIn(this)
        list.items.first { it != UiState<Nothing>() }
        emit(Found(text, list))

        delay(UNTIL_SHOWN)
        first.cancel() // From here on it only loads while its page shows
        awaitCancellation()
    }
}
