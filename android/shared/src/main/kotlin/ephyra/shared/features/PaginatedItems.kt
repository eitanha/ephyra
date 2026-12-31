package ephyra.shared.features

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Query
import ephyra.shared.core.Library
import ephyra.shared.images.InitialImages
import ephyra.shared.images.load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

private const val INITIAL_LIMIT = 100

/** A list that gets longer as the user scrolls. [initialImages] is what its loading screen waits for */
@OptIn(ExperimentalCoroutinesApi::class)
class PaginatedItems(
    library: Library,
    filter: Filter,
    scope: CoroutineScope,
    private val retry: Retry,
    initialImages: (List<Item>) -> InitialImages = { InitialImages() },
) {
    private val limit = MutableStateFlow(INITIAL_LIMIT)

    val items: StateFlow<UiState<List<Item>>> = limit
        .flatMapLatest { library.items(Query.Items(filter), it) }
        .toUiStates()
        .awaitFirst { it.map(initialImages).load() }
        .stateInKeepingLast(scope, retry.requests)

    /** How long the whole list is. Nothing depends on it, so a problem with it is not shown */
    val count: StateFlow<UiState<Int>> = library.count(filter).toUiStates().stateInKeepingLast(scope, retry.requests)

    /** Called when the user nears the end */
    fun loadMore() {
        val isFull = items.value.value?.size == limit.value
        if (isFull) limit.value *= 2
    }

    fun retry() = retry.request()
}
