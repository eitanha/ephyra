package ephyra.tv.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.shared.R as Shared
import ephyra.shared.features.SeasonEpisodes
import ephyra.shared.features.details.DetailsFormatter
import ephyra.shared.features.details.DetailsSection
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.CardRow
import ephyra.tv.components.SeasonChips
import ephyra.tv.components.SectionTitle
import ephyra.tv.ui.Remote
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.entersFromAbove

/**
 * The seasons of a series, and the episodes of one of them. The row opens at the one that will play. Their
 * descriptions only show [below] the top of the page, where there is room for them. Its two rows are the seasons and the episodes.
 * Down comes in at the episodes, since the user is here for those far more often. Up from them leads to the seasons.
 */
@Composable
fun EpisodesSection(
    section: DetailsSection.Seasons,
    page: Item,
    texts: DetailsFormatter,
    cards: DetailsCards,
    remote: Remote,
    choose: (ItemId) -> Unit,
    open: (ItemId) -> Unit,
    row: (Int) -> Modifier,
    below: () -> Float,
) {
    val episodes = section.episodes
    val items = episodes.episodes.orEmpty()
    val cardRow = remember { FocusRequester() }

    Column(Modifier.entersFromAbove(cardRow), Arrangement.spacedBy(12.dp)) {
        Seasons(episodes, texts, choose, row(0))
        key(episodes.loadedSeasonId) { // Another season starts at its own first card
            val shown = remember(items, page.id, cards) { items.map { cards.episode(it, page) } }
            CardRow(shown, DetailsLooks.Episode, remote, { open(items[it].id) }, row(1).focusRequester(cardRow), section.initialIndex, about = below)
        }
    }
}

@Composable
private fun Seasons(episodes: SeasonEpisodes, texts: DetailsFormatter, choose: (ItemId) -> Unit, modifier: Modifier) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(stringResource(Shared.string.details_episodes))
        SeasonChips(episodes, choose, modifier.weight(1f))
        episodes.episodes?.let { Label(texts.episodeCount(it), TextStyles.Status, Colors.Secondary, maxLines = 1) }
    }
}
