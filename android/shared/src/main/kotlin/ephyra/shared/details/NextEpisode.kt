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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The [item] is null when the series has no episodes */
data class NextEpisode(val item: Item?)

/** The episode to go on with in a series. When it is watched to its end, the first one */
fun Library.nextEpisode(series: ItemId): Flow<UiState<NextEpisode>> = find(Query.NextUp(series), 1).orError().withParts { next ->
    if (next.isEmpty()) firstEpisode(series).orError() else flowOf(UiState(NextEpisode(next.first())))
}

/** The specials come before the first season, so they are passed over. A long series can have more than 100 of them */
private fun Library.firstEpisode(series: ItemId): Flow<NextEpisode> {
    val episodes = Query.Items(Filter(kinds = listOf(Kind.EPISODE), parentId = series, sort = Sort.NAME))
    return find(episodes, EPISODES).map { found -> NextEpisode(found.find { it.seasonNumber != 0u } ?: found.firstOrNull()) }
}
