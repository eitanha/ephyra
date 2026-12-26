package ephyra.mobile.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.core.ItemId
import ephyra.shared.features.SeasonEpisodes

/** The seasons of a series. The one whose episodes show is on, and the row opens there */
@Composable
fun SeasonChips(episodes: SeasonEpisodes, choose: (ItemId) -> Unit, modifier: Modifier = Modifier) {
    val current = episodes.seasons.indexOfFirst { it.id == episodes.currentSeason?.id }.coerceAtLeast(0)

    LazyRow(modifier, rememberLazyListState(current), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(episodes.seasons) { season -> Chip(season.name, on = season.id == episodes.currentSeason?.id, { choose(season.id) }) }
    }
}
