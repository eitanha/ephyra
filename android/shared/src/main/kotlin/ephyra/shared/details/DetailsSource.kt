package ephyra.shared.details

import ephyra.core.CoreException
import ephyra.core.Details
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.PlaybackTracks
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.shared.core.Library
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart

/** How many "More like this" has at most */
private const val SIMILAR = 20

/** How many episodes a season shows at most. More than any real one */
private const val EPISODES = 1000

/** What the user chose on the page, which it does not know from the server */
data class Choices(val season: ItemId? = null, val version: String? = null, val tracks: PlaybackTracks? = null)

/** Puts the page of one item together from the library */
@OptIn(ExperimentalCoroutinesApi::class)
class DetailsSource(private val library: Library, private val id: ItemId) {
    /** Also while nobody looks at the page, so coming back to it finds everything where it was */
    private var last: DetailsPage? = null

    fun page(choices: Flow<Choices>): Flow<DetailsPage> = library.details(id)
        .flatMapLatest { page(it, choices.map { chosen -> chosen.season }.distinctUntilChanged()) }
        .map { new -> last?.let(new::orElse) ?: new }
        .onEach { last = it }
        .combine(choices) { page, chosen -> page.copy(file = file(page.details, chosen)) }

    private fun page(details: Details, season: Flow<ItemId?>): Flow<DetailsPage> {
        val item = details.item
        return when (item.kind) {
            Kind.MOVIE -> similar().map { DetailsPage(details, item, Episodes.None, it) }
            Kind.EPISODE -> episodes(item.seriesId, item, season).map { DetailsPage(details, item, it, emptyList()) }
            Kind.SERIES -> library.nextEpisode(id).flatMapLatest { next ->
                combine(episodes(id, next, season), similar()) { episodes, similar -> DetailsPage(details, next, episodes, similar) }
            }
            Kind.SEASON, Kind.EXTRA -> flowOf(DetailsPage(details, item, Episodes.None, emptyList()))
        }
    }

    /** The page is as good without them, so it neither waits for them nor fails with them */
    private fun similar(): Flow<List<Item>?> = library.find(Query.Similar(id), SIMILAR)
        .map<_, List<Item>?> { it }
        .onStart { emit(null) }
        .catch { if (it is CoreException) emit(emptyList()) else throw it }

    /** Opens at the season of [at], unless the user chose another */
    private fun episodes(series: ItemId?, at: Item?, chosen: Flow<ItemId?>): Flow<Episodes?> {
        if (series == null) return flowOf(Episodes.None)

        val inSeries = Filter(kinds = listOf(Kind.SEASON), parent = series, sort = Sort.NAME)
        val seasons = library.find(Query.Items(inSeries)).map { found -> found.sortedBy { it.season == 0u } }
        val current = combine(seasons, chosen) { found, season ->
            found to (found.find { it.id == season } ?: found.find { it.id == at?.seasonId } ?: found.firstOrNull())
        }
        return current
            .flatMapLatest { (seasons, season) -> episodes(season).map { Episodes(seasons, season, it) } }
            .onStart<Episodes?> { emit(null) }
    }

    private fun episodes(season: Item?): Flow<List<Item>?> {
        if (season == null) return flowOf(emptyList())

        val inSeason = Filter(kinds = listOf(Kind.EPISODE), parent = season.id, sort = Sort.NAME)
        return library.find(Query.Items(inSeason), EPISODES)
            .map<_, List<Item>?> { it }
            .onStart { emit(null) }
    }
}

/** Nothing on the page goes away while something newer loads */
private fun DetailsPage.orElse(old: DetailsPage) = copy(
    episodes = episodes?.copy(items = episodes.items ?: old.episodes?.items) ?: old.episodes,
    similar = similar ?: old.similar,
)

private fun file(details: Details, chosen: Choices): ChosenFile? {
    val version = details.versions.find { it.id == chosen.version } ?: details.versions.firstOrNull() ?: return null
    val usual = PlaybackTracks(version.defaultAudio ?: version.audio.firstOrNull()?.index, version.defaultSubtitles)
    return ChosenFile(version, chosen.tracks ?: usual)
}
