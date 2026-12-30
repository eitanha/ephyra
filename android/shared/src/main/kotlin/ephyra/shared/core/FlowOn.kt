package ephyra.shared.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * [flowOn] for what can fail right after a value, such as the stored answer without a server. With [flowOn] alone, the problem
 * overtakes the value on the way to the other thread, and the value is lost
 */
fun <T> Flow<T>.flowOnInOrder(dispatcher: CoroutineDispatcher): Flow<T> =
    map { Result.success(it) }.catch { emit(Result.failure(it)) }.flowOn(dispatcher).map { it.getOrThrow() }
