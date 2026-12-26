package ephyra.shared.core

import ephyra.core.CoreException
import ephyra.core.CoreLibraryInterface
import ephyra.core.Details
import ephyra.core.Filter
import ephyra.core.Intro
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.core.Query
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** The movies and shows of the open account. Each flow gives the stored answer, then the server's, then every change */
class Library(
    private val core: CoreLibraryInterface,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    fun find(query: Query, limit: Int = 100): Flow<List<Item>> =
        answers(stored = { core.cachedItems(query, limit.toUInt()) }, ask = { core.items(query, limit.toUInt()) })

    /** How many items there are */
    fun count(filter: Filter): Flow<Int> =
        answers(stored = { core.cachedCount(filter)?.toInt() }, ask = { core.count(filter).toInt() })

    /** The genres that items of this kind have, by name */
    fun genres(kind: Kind): Flow<List<String>> = answers(stored = { core.cachedGenres(kind) }, ask = { core.genres(kind) })

    fun details(id: ItemId): Flow<Details> = answers(stored = { core.cachedDetails(id) }, ask = { core.details(id) })

    /** Where the intro of a file is, when the server has marked it. Asked once, since it does not change while the file plays */
    @Throws(CoreException::class)
    suspend fun intro(version: String): Intro? = withContext(background) { core.intro(version) }

    @Throws(CoreException::class)
    suspend fun mark(id: ItemId, mark: Mark) = withContext(background) { core.mark(id, mark) }

    /**
     * Without the stored answer that comes first, for what must not be old, such as which episode to play. The core gives an answer
     * that is at most 30 seconds old
     */
    fun fresh() = Library(NothingStored(core), background)

    private fun <T : Any> answers(stored: suspend () -> T?, ask: suspend () -> T): Flow<T> = flow {
        while (true) {
            val version = core.version()

            stored()?.let { emit(it) }
            emit(ask())

            core.waitForChange(sinceVersion = version)
        }
    }.distinctUntilChanged().flowOn(background)
}

private class NothingStored(private val core: CoreLibraryInterface) : CoreLibraryInterface by core {
    override suspend fun cachedItems(query: Query, limit: UInt) = null
    override suspend fun cachedCount(filter: Filter) = null
    override suspend fun cachedGenres(kind: Kind) = null
    override suspend fun cachedDetails(id: ItemId) = null
}
