package ephyra.shared.details

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.shared.core.Library
import ephyra.shared.core.UiState
import ephyra.shared.core.orError
import ephyra.shared.core.withParts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** How many episodes are asked for at most. More than any real season has */
internal const val EPISODES = 1000

/**
 * The seasons of [series], opened at the one of [at] unless the user [chose][chosen] another. When the episodes of one season
 * fail, the seasons stay, and choosing another one still works
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun Library.episodes(series: ItemId?, at: Item?, chosen: Flow<ItemId?>): Flow<UiState<Episodes>> {
    if (series == null) return flowOf(UiState(Episodes.None))

    val inSeries = Filter(kinds = listOf(Kind.SEASON), parentId = series, sort = Sort.NAME)
    val seasons = find(Query.Items(inSeries)).map { found -> found.sortedBy { it.seasonNumber == 0u } }.orError()

    return seasons.withParts { found ->
        chosen.flatMapLatest { season ->
            val current = found.find { it.id == season } ?: found.find { it.id == at?.seasonId } ?: found.firstOrNull()
            episodes(current).map { UiState(Episodes(found, current, it.value), it.error) }
        }
    }.onStart { emit(UiState()) }
}

/** What is still missing in these is taken from the [old] ones, so nothing goes away while another season loads */
fun Episodes?.orElse(old: Episodes?) = this?.copy(items = items ?: old?.items) ?: old

private fun Library.episodes(season: Item?): Flow<UiState<List<Item>>> {
    if (season == null) return flowOf(UiState(emptyList()))

    val inSeason = Filter(kinds = listOf(Kind.EPISODE), parentId = season.id, sort = Sort.NAME)
    return find(Query.Items(inSeason), EPISODES).orError().onStart { emit(UiState()) }
}
