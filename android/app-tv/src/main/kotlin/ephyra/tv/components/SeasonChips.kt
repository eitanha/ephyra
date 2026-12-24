package ephyra.tv.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.core.ItemId
import ephyra.shared.details.Episodes

/** The seasons of a series. The one whose episodes show is on */
@Composable
fun SeasonChips(episodes: Episodes, choose: (ItemId) -> Unit, modifier: Modifier = Modifier) = ChipRow(
    episodes.seasons,
    modifier,
    first = episodes.seasons.indexOfFirst { it.id == episodes.current?.id }.coerceAtLeast(0),
) { season, chip ->
    Chip(season.name, { choose(season.id) }, on = season.id == episodes.current?.id, height = 26.dp, chip)
}
