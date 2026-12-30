package ephyra.shared.features

import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Query
import ephyra.core.Sort
import ephyra.shared.core.Library
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The [item] is null when the series has no episodes */
data class NextEpisode(val item: Item?)

/** The episode to go on with in a series. When it is watched to its end, the first one */
fun Library.nextEpisode(seriesId: ItemId): Flow<UiState<NextEpisode>> = items(Query.NextUp(seriesId), 1).toUiStates().flatMapValue { next ->
    if (next.isEmpty()) firstEpisode(seriesId).toUiStates() else flowOf(UiState(NextEpisode(next.first())))
}

/** The specials come before the first season, so they are passed over. A long series can have more than 100 of them */
private fun Library.firstEpisode(seriesId: ItemId): Flow<Result<NextEpisode>> {
    val episodes = Query.Items(Filter(kinds = listOf(Kind.EPISODE), parentId = seriesId, sort = Sort.NAME))
    return items(episodes, MAX_EPISODES).map { answer ->
        answer.map { found -> NextEpisode(found.find { it.seasonNumber != 0u } ?: found.firstOrNull()) }
    }
}
