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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The episode to go on with in a series. When it is watched to its end, the first one. Null when it has none */
@OptIn(ExperimentalCoroutinesApi::class)
fun Library.nextEpisode(series: ItemId): Flow<Item?> = find(Query.NextUp(series), 1).flatMapLatest { next ->
    if (next.isEmpty()) firstEpisode(series) else flowOf(next.first())
}

/** The specials come before the first season, so they are passed over */
private fun Library.firstEpisode(series: ItemId): Flow<Item?> {
    val episodes = Query.Items(Filter(kinds = listOf(Kind.EPISODE), parent = series, sort = Sort.NAME))
    return find(episodes).map { found -> found.find { it.season != 0u } ?: found.firstOrNull() }
}
