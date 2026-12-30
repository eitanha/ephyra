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
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.Query
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** A track that the user chose in a menu, for one version of [item] */
data class SelectedTrack(val item: Item, val version: MediaVersion, val selection: PlaybackSelection)

/** The movies and shows of the open account. Each flow gives the stored answer, then the server's, then every change */
class Library(
    private val core: CoreLibraryInterface,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val mutableSelectedTracks = MutableSharedFlow<SelectedTrack>()

    /** Each track as the user chooses it, for the pages that are still open */
    val selectedTracks: Flow<SelectedTrack> = mutableSelectedTracks

    fun items(query: Query, limit: Int = 100): Flow<List<Item>> =
        answers(cached = { core.cachedItems(query, limit.toUInt()) }, request = { core.items(query, limit.toUInt()) })

    /** How many items there are */
    fun count(filter: Filter): Flow<Int> =
        answers(cached = { core.cachedCount(filter)?.toInt() }, request = { core.count(filter).toInt() })

    /** The genres that items of this kind have, by name */
    fun genres(kind: Kind): Flow<List<String>> = answers(cached = { core.cachedGenres(kind) }, request = { core.genres(kind) })

    fun details(itemId: ItemId): Flow<Details> = answers(cached = { core.cachedDetails(itemId) }, request = { core.details(itemId) })

    /** Where the intro of a file is, when the server has marked it. Asked once, since it does not change while the file plays */
    @Throws(CoreException::class)
    suspend fun intro(versionId: String): Intro? = withContext(dispatcher) { core.intro(versionId) }

    @Throws(CoreException::class)
    suspend fun mark(itemId: ItemId, mark: Mark) = withContext(dispatcher) { core.mark(itemId, mark) }

    /** Remembers a track that the user chose. In an episode, the others of its series then start with it too */
    @Throws(CoreException::class)
    suspend fun chooseTrack(track: SelectedTrack) {
        mutableSelectedTracks.emit(track)
        withContext(dispatcher) { core.chooseTrack(track.item, track.version, track.selection) }
    }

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
    }.distinctUntilChanged().flowOn(dispatcher)
}

private class UncachedLibrary(private val core: CoreLibraryInterface) : CoreLibraryInterface by core {
    override suspend fun cachedItems(query: Query, limit: UInt) = null
    override suspend fun cachedCount(filter: Filter) = null
    override suspend fun cachedGenres(kind: Kind) = null
    override suspend fun cachedDetails(id: ItemId) = null
}
