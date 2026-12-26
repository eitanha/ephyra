package ephyra.tv.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.core.ItemId
import ephyra.shared.features.SeasonEpisodes

/** The seasons of a series. The one whose episodes show is on */
@Composable
fun SeasonChips(episodes: SeasonEpisodes, choose: (ItemId) -> Unit, modifier: Modifier = Modifier) = ChipRow(
    episodes.seasons,
    modifier,
    first = episodes.seasons.indexOfFirst { it.id == episodes.currentSeason?.id }.coerceAtLeast(0),
) { season, chip ->
    Chip(season.name, { choose(season.id) }, on = season.id == episodes.currentSeason?.id, height = 26.dp, chip)
}
