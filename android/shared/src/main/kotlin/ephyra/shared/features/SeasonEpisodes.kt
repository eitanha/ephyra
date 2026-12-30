package ephyra.shared.features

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
import kotlinx.coroutines.flow.onStart

/**
 * The seasons of a series, and the [episodes] of the [currentSeason]. Until those are here, they are the ones of the season
 * before, or null
 */
data class SeasonEpisodes(val seasons: List<Item>, val currentSeason: Item?, val episodes: List<Item>?) {
    /** The season that the [episodes] are of. A season starts with the specials that aired in it, which say another one */
    val loadedSeasonId: ItemId? get() = episodes?.lastOrNull()?.seasonId

    companion object {
        val Empty = SeasonEpisodes(emptyList(), null, emptyList())
    }
}

/** How many episodes are asked for at most. More than any real season has */
internal const val MAX_EPISODES = 1000

/**
 * The seasons of a series, opened at the one of the [currentEpisode] unless the user selected another. When the episodes of one
 * season fail, the seasons stay, and selecting another one still works
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun Library.seasonEpisodes(
    seriesId: ItemId?,
    currentEpisode: Item?,
    selectedSeasonId: Flow<ItemId?>,
): Flow<UiState<SeasonEpisodes>> {
    if (seriesId == null) return flowOf(UiState(SeasonEpisodes.Empty))

    val inSeries = Filter(kinds = listOf(Kind.SEASON), parentId = seriesId, sort = Sort.NAME)
    val seasons = items(Query.Items(inSeries))
        .map { answer -> answer.map { found -> found.sortedBy { it.seasonNumber == 0u } } }
        .toUiStates()

    return seasons.flatMapValue { found ->
        selectedSeasonId.flatMapLatest { seasonId ->
            val currentSeason = found.find { it.id == seasonId } ?: found.find { it.id == currentEpisode?.seasonId } ?: found.firstOrNull()
            episodes(currentSeason).map { UiState(SeasonEpisodes(found, currentSeason, it.value), it.error) }
        }
    }.onStart { emit(UiState()) }
}

/** What is still missing in these is taken from the [old] ones, so nothing goes away while another season loads */
fun SeasonEpisodes?.orElse(old: SeasonEpisodes?) = this?.copy(episodes = episodes ?: old?.episodes) ?: old

private fun Library.episodes(season: Item?): Flow<UiState<List<Item>>> {
    if (season == null) return flowOf(UiState(emptyList()))

    val inSeason = Filter(kinds = listOf(Kind.EPISODE), parentId = season.id, sort = Sort.NAME)
    return items(Query.Items(inSeason), MAX_EPISODES).toUiStates().onStart { emit(UiState()) }
}
