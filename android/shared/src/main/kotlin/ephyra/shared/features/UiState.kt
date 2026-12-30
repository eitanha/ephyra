package ephyra.shared.features

import ephyra.core.CoreException
import ephyra.shared.core.Library
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long a page waits for its first screen, once it has its data. Provisional */
private val INITIAL_IMAGES_TIMEOUT = 3.seconds

/** What a page shows. Loading means it has neither yet */
data class UiState<T>(val value: T? = null, val error: CoreException? = null)

/** Never fails: what went wrong comes with the last value. So one part of a page can fail, and the others go on */
fun <T> Flow<T>.catchErrors(): Flow<UiState<T>> = flow {
    var last: T? = null
    val states = onEach { last = it }.map { UiState(value = it) }

    emitAll(states.catch { error -> if (error is CoreException) emit(UiState(last, error)) else throw error })
}

/**
 * Adds the parts that belong to a value. They start again only for another value, so an error that comes with the same one does
 * not make them load twice
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun <T, R> Flow<UiState<T>>.flatMapValue(transform: (T) -> Flow<UiState<R>>): Flow<UiState<R>> = channelFlow {
    val states = stateIn(this)
    val transformed = states.map { it.value }.distinctUntilChanged().flatMapLatest { if (it == null) flowOf(UiState()) else transform(it) }

    combine(states, transformed) { state, result -> UiState(result.value, state.error ?: result.error) }.collect(::send)
}

/**
 * Holds the first value back until [load] is done, for 3 seconds at most. [load] gets that value and the newer ones that come
 * meanwhile, up to the first problem, since what is missing then does not come any more. When the time is up it goes on, for what is
 * still loading. Once a value went through, everything goes straight on, also when the page is opened again
 */
fun <T : Any> Flow<UiState<T>>.awaitFirst(load: suspend (Flow<T>) -> Unit): Flow<UiState<T>> {
    var wasShown = false

    return channelFlow {
        val states = stateIn(this)
        val first = states.first { it.value != null || it.error != null }

        if (first.value != null && !wasShown) {
            val loading = launch { load(states.valuesUntilError()) }
            withTimeoutOrNull(INITIAL_IMAGES_TIMEOUT) { loading.join() }
        }
        states.collect {
            wasShown = wasShown || it.value != null
            send(it)
        }
    }
}

private fun <T : Any> Flow<UiState<T>>.valuesUntilError(): Flow<T> = transformWhile { state ->
    state.value?.let { emit(it) }
    state.error == null
}

/**
 * After something went wrong it hears of no change any more. So the next one loads everything again. Without a server, the pages learn
 * that way where the user left a film
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun <T> Flow<UiState<T>>.reloadOnChangeAfterError(library: Library): Flow<UiState<T>> = flow {
    do {
        val version = library.version()
        var hasChanged = false

        val untilChange = transformLatest<UiState<T>, UiState<T>?> { state ->
            emit(state)
            if (state.error != null) {
                library.waitForChange(version)
                emit(null)
            }
        }
        untilChange.takeWhile { state -> (state != null).also { hasChanged = !it } }.collect { state -> state?.let { emit(it) } }
    } while (hasChanged)
}

/**
 * Keeps the last value on the page when something goes wrong. [retries] loads once more, for "Try again". What comes from a [library] is
 * also loaded again when something in it changes after that
 */
fun <T> Flow<T>.asUiState(scope: CoroutineScope, retries: Flow<Unit> = emptyFlow(), library: Library? = null): StateFlow<UiState<T>> =
    catchErrors().stateInKeepingLast(scope, retries, library)

/** The same for a page of parts that already say what went wrong */
@OptIn(ExperimentalCoroutinesApi::class)
fun <T> Flow<UiState<T>>.stateInKeepingLast(
    scope: CoroutineScope,
    retries: Flow<Unit> = emptyFlow(),
    library: Library? = null,
): StateFlow<UiState<T>> {
    var last: T? = null

    val states = if (library == null) this else reloadOnChangeAfterError(library)
    val loading = states.onStart { emit(UiState()) }.map { state ->
        last = state.value ?: last
        UiState(last, state.error)
    }
    return retries.onStart { emit(Unit) }
        .flatMapLatest { loading }
        .stateIn(scope, SharingStarted.WhileSubscribed(), UiState())
}
