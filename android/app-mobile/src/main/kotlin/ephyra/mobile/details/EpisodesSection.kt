package ephyra.mobile.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.mobile.R
import ephyra.mobile.components.CardRow
import ephyra.mobile.components.Chip
import ephyra.mobile.components.DropButton
import ephyra.mobile.components.Option
import ephyra.mobile.components.OptionList
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.details.Episodes
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.texts.DetailsTexts

/** The seasons of a series, and the episodes of one of them. The row opens at [next], the one that will play */
@Composable
fun EpisodesSection(episodes: Episodes, next: Item?, page: Item, texts: DetailsTexts, actions: DetailsActions) {
    val items = episodes.items.orEmpty()
    val count = episodes.items?.let(texts::count).orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (isWide()) WideHeader(episodes, count, actions.season) else PhoneHeader(episodes, count, actions.season)
        key(items.firstOrNull()?.seasonId) { // Another season starts at its own first card
            val row = rememberLazyListState(items.indexOfFirst { it.id == next?.id }.coerceAtLeast(0))
            CardRow(items, row) { EpisodeCard(it, isCurrent = it.id == page.id, texts) { actions.openInSeries(it.id) } }
        }
    }
}

@Composable
private fun PhoneHeader(episodes: Episodes, count: String, choose: (ItemId) -> Unit) {
    val seasons = episodes.seasons

    Column(Modifier.padding(sideEdges()), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Title(Modifier.weight(1f))
            DropButton(
                episodes.current?.name.orEmpty(),
                OptionList(
                    stringResource(R.string.details_season),
                    seasons.map { Option(it.name) },
                    selected = seasons.indexOfFirst { it.id == episodes.current?.id },
                    choose = { choose(seasons[it].id) },
                ),
            )
        }
        Label(count, TextStyles.PageDetail, Colors.Detail, lines = 1)
    }
}

@Composable
private fun WideHeader(episodes: Episodes, count: String, choose: (ItemId) -> Unit) {
    val current = episodes.seasons.indexOfFirst { it.id == episodes.current?.id }.coerceAtLeast(0)

    Row(Modifier.padding(sideEdges()), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
        Title()
        LazyRow(Modifier.weight(1f), rememberLazyListState(current), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(episodes.seasons) { season -> Chip(season.name, on = season.id == episodes.current?.id, { choose(season.id) }) }
        }
        Label(count, TextStyles.LargeFacts, Colors.Detail, lines = 1)
    }
}

@Composable
private fun Title(modifier: Modifier = Modifier) =
    Label(stringResource(Shared.string.details_episodes), sizes().sectionTitle, Colors.Text, lines = 1, modifier.semantics { heading() })
