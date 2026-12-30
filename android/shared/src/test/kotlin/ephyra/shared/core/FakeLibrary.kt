package ephyra.shared.core

import ephyra.core.CoreException
import ephyra.core.CoreLibraryInterface
import ephyra.core.Details
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.Query
import java.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** Answers like a server that has these [items] */
class FakeLibrary : CoreLibraryInterface {
    val items = mutableListOf<Item>()
    val details = mutableMapOf<ItemId, Details>()
    val watching = MutableStateFlow(emptyList<Item>())
    val next = MutableStateFlow(emptyList<Item>())
    val history = MutableStateFlow(emptyList<Item>())
    val version = MutableStateFlow(0UL)
    val stored = mutableMapOf<Query, List<Item>>()
    val storedDetails = mutableMapOf<ItemId, Details>()
    val chosenTracks = mutableListOf<Triple<ItemId, String, PlaybackSelection>>()
    var before: suspend (Query) -> Unit = {}

    override suspend fun items(query: Query, limit: UInt): List<Item> {
        before(query)
        return when (query) {
            is Query.Items -> items.filter { query.v1.matches(it) }.take(limit.toInt())
            is Query.NextUp -> next.value
            is Query.History -> history.value
            else -> watching.value
        }
    }

    private fun Filter.matches(item: Item) =
        (ids.isEmpty() || item.id in ids) && item.kind in kinds && (genre == null || genre in item.genres) &&
            (search?.let { item.name.contains(it, ignoreCase = true) } ?: true) &&
            (parentId == null || parentId == item.seriesId || parentId == item.seasonId)

    override fun version() = version.value

    override suspend fun waitForChange(sinceVersion: ULong) {
        version.first { it > sinceVersion }
    }

    override suspend fun cachedItems(query: Query, limit: UInt) = stored[query]
    override suspend fun count(filter: Filter) = items.count { filter.matches(it) }.toUInt()
    override suspend fun cachedCount(filter: Filter) = null
    override suspend fun genres(kind: Kind) = items.filter { it.kind == kind }.flatMap { it.genres }.distinct().sorted()
    override suspend fun cachedGenres(kind: Kind) = null
    override suspend fun cachedDetails(itemId: ItemId) = storedDetails[itemId]
    override suspend fun details(itemId: ItemId) = details[itemId] ?: throw CoreException.Unreachable("no $itemId")
    override suspend fun intro(versionId: String) = null
    override suspend fun mark(itemId: ItemId, mark: Mark) = Unit

    override suspend fun chooseTrack(item: Item, version: MediaVersion, selection: PlaybackSelection) {
        chosenTracks += Triple(item.id, version.id, selection)
    }
}

fun item(id: String, kind: Kind, vararg genres: String, of: Item? = null, season: Item? = null) = Item(
    id = id, kind = kind, name = id, overview = null, year = null, lastYear = null, rating = null,
    genres = genres.toList(), seasonCount = null, duration = null, poster = null, backdrop = null, logo = null,
    seriesName = of?.name, seriesId = of?.id, seasonId = season?.id, seasonNumber = null, episodeNumber = null,
    watched = false, unwatchedCount = null, favorite = false, position = Duration.ZERO,
)

fun details(of: Item, versions: List<MediaVersion> = emptyList()) = Details(
    item = of, score = null, criticScore = null, releaseDate = null, addedDate = null, airing = null, episodeCount = null,
    studios = emptyList(), tags = emptyList(), people = emptyList(), chapters = emptyList(), extras = emptyList(),
    versions = versions,
)
