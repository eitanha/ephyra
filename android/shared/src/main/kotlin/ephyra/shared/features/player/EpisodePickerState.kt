package ephyra.shared.features.player

import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.shared.core.Library
import ephyra.shared.features.UiState
import ephyra.shared.features.orElse
import ephyra.shared.features.seasonEpisodes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningReduce

/** The seasons of the series that the [currentItem] is of, and the episodes of the one the user looks at */
class EpisodePickerState(library: Library, currentItem: Flow<Item>) {
    /** Null means the season that plays */
    private val selectedSeasonId = MutableStateFlow<ItemId?>(null)

    /** Each time the page collects them, they start anew at what plays */
    @OptIn(ExperimentalCoroutinesApi::class)
    val episodes = currentItem.distinctUntilChangedBy { it.id }
        .flatMapLatest { library.seasonEpisodes(it.seriesId, it, selectedSeasonId) }
        .runningReduce { old, new -> UiState(new.value.orElse(old.value), new.error) }
        .onStart { selectedSeasonId.value = null }

    fun selectSeason(seasonId: ItemId) {
        selectedSeasonId.value = seasonId
    }
}
