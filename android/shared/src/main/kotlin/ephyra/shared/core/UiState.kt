package ephyra.shared.core

import ephyra.core.CoreException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/** What a page shows. Loading means it has neither yet */
data class UiState<T>(val value: T? = null, val error: CoreException? = null)

/** Keeps the last value on the page when something goes wrong. [again] loads once more, for "Try again" */
@OptIn(ExperimentalCoroutinesApi::class)
fun <T> Flow<T>.asUiState(scope: CoroutineScope, again: Flow<Unit> = emptyFlow()): StateFlow<UiState<T>> {
    var last: T? = null

    val loading = onEach { last = it }
        .map { UiState(value = it) }
        .onStart { emit(UiState(last)) }
        .catch { error ->
            if (error !is CoreException) throw error
            emit(UiState(last, error))
        }
    return again.onStart { emit(Unit) }
        .flatMapLatest { loading }
        .stateIn(scope, SharingStarted.WhileSubscribed(), UiState())
}
