package ephyra.shared.details

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.shared.core.Library
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** How many episodes a season shows at most. More than any real one */
private const val EPISODES = 1000

/** The seasons of [series], opened at the one of [at] unless the user [chose][chosen] another. Null until they are here */
@OptIn(ExperimentalCoroutinesApi::class)
fun Library.episodes(series: ItemId?, at: Item?, chosen: Flow<ItemId?>): Flow<Episodes?> {
    if (series == null) return flowOf(Episodes.None)

    val inSeries = Filter(kinds = listOf(Kind.SEASON), parent = series, sort = Sort.NAME)
    val seasons = find(Query.Items(inSeries)).map { found -> found.sortedBy { it.season == 0u } }
    val current = combine(seasons, chosen) { found, season ->
        found to (found.find { it.id == season } ?: found.find { it.id == at?.seasonId } ?: found.firstOrNull())
    }
    return current
        .flatMapLatest { (seasons, season) -> episodes(season).map { Episodes(seasons, season, it) } }
        .onStart<Episodes?> { emit(null) }
}

/** What is still missing in these is taken from the [old] ones, so nothing goes away while another season loads */
fun Episodes?.orElse(old: Episodes?) = this?.copy(items = items ?: old?.items) ?: old

private fun Library.episodes(season: Item?): Flow<List<Item>?> {
    if (season == null) return flowOf(emptyList())

    val inSeason = Filter(kinds = listOf(Kind.EPISODE), parent = season.id, sort = Sort.NAME)
    return find(Query.Items(inSeason), EPISODES)
        .map<_, List<Item>?> { it }
        .onStart { emit(null) }
}
