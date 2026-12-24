package ephyra.shared.browse

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Query
import ephyra.shared.core.Library
import ephyra.shared.core.UiState
import ephyra.shared.core.asUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest

private const val START = 100

/** A list that gets longer as the user scrolls */
@OptIn(ExperimentalCoroutinesApi::class)
class GrowingList(library: Library, filter: Filter, scope: CoroutineScope) {
    private val limit = MutableStateFlow(START)
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val items: StateFlow<UiState<List<Item>>> = limit
        .flatMapLatest { library.find(Query.Items(filter), it) }
        .asUiState(scope, again)

    /** How long the whole list is. Nothing depends on it, so a problem with it is not shown */
    val count: StateFlow<UiState<Int>> = library.count(filter).asUiState(scope, again)

    /** Called when the user nears the end */
    fun more() {
        val isFull = items.value.value?.size == limit.value
        if (isFull) limit.value *= 2
    }

    fun tryAgain() {
        again.tryEmit(Unit)
    }
}
