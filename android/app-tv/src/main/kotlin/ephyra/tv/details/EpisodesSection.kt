package ephyra.tv.details

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.shared.details.Episodes
import ephyra.tv.R
import ephyra.tv.components.CardRow
import ephyra.tv.components.Chip
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.Remote
import ephyra.tv.ui.TextStyles

/**
 * The seasons of a series, and the episodes of one of them. The row opens at [next], the one that will play. Their
 * descriptions only show [below] the top of the page, where there is room for them. Its two rows are the seasons and the episodes.
 * Down comes in at the episodes, since the user is here for those far more often. Up from them leads to the seasons.
 */
@Composable
fun EpisodesSection(
    episodes: Episodes,
    next: Item?,
    page: Item,
    texts: DetailsTexts,
    cards: DetailsCards,
    remote: Remote,
    choose: (ItemId) -> Unit,
    open: (ItemId) -> Unit,
    row: (Int) -> Modifier,
    below: () -> Float,
) {
    val items = episodes.items.orEmpty()
    val first = items.indexOfFirst { it.id == next?.id }.coerceAtLeast(0)

    val cardRow = remember { FocusRequester() }

    Column(Modifier.entersFromAbove(cardRow), Arrangement.spacedBy(12.dp)) {
        Seasons(episodes, texts, choose, row(0))
        key(items.firstOrNull()?.seasonId) { // Another season starts at its own first card
            val shown = remember(items, page.id, cards) { items.map { cards.episode(it, page) } }
            CardRow(shown, DetailsLooks.Episode, remote, { open(items[it].id) }, row(1).focusRequester(cardRow), first, about = below)
        }
    }
}

/** Goes to [to] with Down. While there is nothing in it, the remote goes to what is there */
private fun Modifier.entersFromAbove(to: FocusRequester) = focusProperties {
    onEnter = { if (requestedFocusDirection == FocusDirection.Down) to.requestFocus() }
}.focusGroup()

@Composable
private fun Seasons(episodes: Episodes, texts: DetailsTexts, choose: (ItemId) -> Unit, modifier: Modifier) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(stringResource(R.string.details_episodes))
        ChipRow(
            episodes.seasons,
            modifier.weight(1f),
            first = episodes.seasons.indexOfFirst { it.id == episodes.current?.id }.coerceAtLeast(0),
        ) { season, chip ->
            Chip(season.name, { choose(season.id) }, on = season.id == episodes.current?.id, height = 26.dp, chip)
        }
        episodes.items?.let { Label(texts.count(it), TextStyles.Status, Colors.Secondary, lines = 1) }
    }
}
