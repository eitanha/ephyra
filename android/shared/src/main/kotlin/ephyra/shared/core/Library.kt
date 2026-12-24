package ephyra.shared.core

import ephyra.core.CoreException
import ephyra.core.CoreLibraryInterface
import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.ItemId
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
    fun find(query: Query, limit: Int = 100): Flow<List<Item>> = flow {
        while (true) {
            val version = core.version()

            core.cached(query, limit.toUInt())?.let { emit(it) }
            emit(core.find(query, limit.toUInt()))

            core.waitForChange(since = version)
        }
    }.distinctUntilChanged().flowOn(background)

    fun details(id: ItemId): Flow<Details> = flow {
        while (true) {
            val version = core.version()

            core.cachedDetails(id)?.let { emit(it) }
            emit(core.details(id))

            core.waitForChange(since = version)
        }
    }.distinctUntilChanged().flowOn(background)

    @Throws(CoreException::class)
    suspend fun mark(id: ItemId, mark: Mark) = withContext(background) { core.mark(id, mark) }
}
