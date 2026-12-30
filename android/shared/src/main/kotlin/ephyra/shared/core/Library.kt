package ephyra.shared.core

import ephyra.core.CoreLibraryInterface
import ephyra.core.Details
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Query
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/** The movies and shows of the open account. Each flow gives the stored answer, then the server's, then every change */
class Library(
    private val core: CoreLibraryInterface,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    fun items(query: Query, limit: Int = 100): Flow<List<Item>> =
        answers(cached = { core.cachedItems(query, limit.toUInt()) }, request = { core.items(query, limit.toUInt()) })

    /** How many items there are */
    fun count(filter: Filter): Flow<Int> =
        answers(cached = { core.cachedCount(filter)?.toInt() }, request = { core.count(filter).toInt() })

    /** The genres that items of this kind have, by name */
    fun genres(kind: Kind): Flow<List<String>> = answers(cached = { core.cachedGenres(kind) }, request = { core.genres(kind) })

    fun details(itemId: ItemId): Flow<Details> = answers(cached = { core.cachedDetails(itemId) }, request = { core.details(itemId) })

    /** Goes up with every change */
    fun version(): ULong = core.version()

    suspend fun waitForChange(sinceVersion: ULong) = withContext(dispatcher) { core.waitForChange(sinceVersion) }

    /**
     * Without the stored answer that comes first, for what must not be old, such as which episode to play. The core gives an answer
     * that is at most 30 seconds old
     */
    fun withoutCache() = Library(UncachedLibrary(core), dispatcher)

    private fun <T : Any> answers(cached: suspend () -> T?, request: suspend () -> T): Flow<T> = flow {
        while (true) {
            val version = core.version()

            cached()?.let { emit(it) }
            emit(request())

            core.waitForChange(sinceVersion = version)
        }
    }.distinctUntilChanged().flowOnInOrder(dispatcher)
}

private class UncachedLibrary(private val core: CoreLibraryInterface) : CoreLibraryInterface by core {
    override suspend fun cachedItems(query: Query, limit: UInt) = null
    override suspend fun cachedCount(filter: Filter) = null
    override suspend fun cachedGenres(kind: Kind) = null
    override suspend fun cachedDetails(id: ItemId) = null
}
