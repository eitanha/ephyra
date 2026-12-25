package ephyra.mobile.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.mobile.R
import ephyra.mobile.components.CardRow
import ephyra.mobile.components.DropButton
import ephyra.mobile.components.Option
import ephyra.mobile.components.OptionList
import ephyra.mobile.components.SeasonChips
import ephyra.mobile.ui.Sizes
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.details.DetailsSection
import ephyra.shared.details.Episodes
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.texts.DetailsTexts

private val UnderHeader = 16.dp

/** How much is above the pictures of the episodes */
fun Density.episodesHeader(isWide: Boolean, sizes: Sizes) =
    sizes.chip + UnderHeader + if (isWide) 0.dp else 8.dp + heightOf(TextStyles.PageDetail)

/** The seasons of a series, and the episodes of one of them. The row opens at the one that will play */
@Composable
fun EpisodesSection(section: DetailsSection.Seasons, page: Item, texts: DetailsTexts, actions: DetailsActions) {
    val episodes = section.episodes
    val items = episodes.items.orEmpty()
    val count = episodes.items?.let(texts::count).orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(UnderHeader)) {
        if (isWide()) WideHeader(episodes, count, actions.season) else PhoneHeader(episodes, count, actions.season)
        key(episodes.shown) { // Another season starts at its own first card
            CardRow(items, rememberLazyListState(section.opensAt)) { EpisodeCard(it, isCurrent = it.id == page.id, texts) { actions.openInSeries(it.id) } }
        }
    }
}

@Composable
private fun PhoneHeader(episodes: Episodes, count: String, choose: (ItemId) -> Unit) {
    val seasons = episodes.seasons

    Column(Modifier.padding(sideEdges()), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Title()
            Box(Modifier.weight(1f), Alignment.CenterEnd) {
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
        }
        Label(count, TextStyles.PageDetail, Colors.Detail, lines = 1)
    }
}

@Composable
private fun WideHeader(episodes: Episodes, count: String, choose: (ItemId) -> Unit) {
    Row(Modifier.padding(sideEdges()), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
        Title()
        SeasonChips(episodes, choose, Modifier.weight(1f))
        Label(count, TextStyles.LargeFacts, Colors.Detail, lines = 1)
    }
}

@Composable
private fun Title() =
    Label(stringResource(Shared.string.details_episodes), sizes().sectionTitle, Colors.Text, lines = 1, Modifier.semantics { heading() })
