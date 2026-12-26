package ephyra.shared.browse

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Query
import ephyra.shared.core.Library
import ephyra.shared.core.Retry
import ephyra.shared.core.UiState
import ephyra.shared.core.asUiState
import ephyra.shared.core.keepLast
import ephyra.shared.core.orError
import ephyra.shared.core.waitFor
import ephyra.shared.images.InitialImages
import ephyra.shared.images.load
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

private const val START = 100

/** A list that gets longer as the user scrolls. [firstScreen] is what its loading screen waits for */
@OptIn(ExperimentalCoroutinesApi::class)
class GrowingList(
    library: Library,
    filter: Filter,
    scope: CoroutineScope,
    private val retry: Retry,
    firstScreen: (List<Item>) -> InitialImages = { InitialImages() },
) {
    private val limit = MutableStateFlow(START)

    val items: StateFlow<UiState<List<Item>>> = limit
        .flatMapLatest { library.find(Query.Items(filter), it) }
        .orError()
        .waitFor { it.map(firstScreen).load() }
        .keepLast(scope, retry.pressed)

    /** How long the whole list is. Nothing depends on it, so a problem with it is not shown */
    val count: StateFlow<UiState<Int>> = library.count(filter).asUiState(scope, retry.pressed)

    /** Called when the user nears the end */
    fun more() {
        val isFull = items.value.value?.size == limit.value
        if (isFull) limit.value *= 2
    }

    fun tryAgain() = retry.press()
}
