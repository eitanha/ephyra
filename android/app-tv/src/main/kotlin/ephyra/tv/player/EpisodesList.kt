package ephyra.tv.player

import android.content.res.Resources
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.shared.R as Shared
import ephyra.shared.features.SeasonEpisodes
import ephyra.shared.features.UiState
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.format.progress
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.CardContent
import ephyra.tv.components.CardRow
import ephyra.tv.components.SeasonChips
import ephyra.tv.ui.Remote
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus
import kotlin.time.Duration
import kotlin.time.toJavaDuration

/** The seasons of the series, and the episodes of one of them. The remote starts on the one that [plays], which is at [position] */
@Composable
fun EpisodesList(
    state: UiState<SeasonEpisodes>,
    plays: Item,
    position: Duration,
    remote: Remote,
    choose: (ItemId) -> Unit,
    play: (ItemId) -> Unit,
) {
    val (episodes, error) = state
    val resources = LocalResources.current
    val items = episodes?.episodes.orEmpty()
    val cards = remember(items, resources) { items.map { card(it, plays, position, resources) } }
    var inSeasons by remember { mutableStateOf(false) }

    SheetHeader(stringResource(Shared.string.details_episodes), plays.seriesName.orEmpty()) {
        // Not before the seasons are here, since they open at the one that plays
        if (episodes == null) Spacer(Modifier.weight(1f))
        else SeasonChips(episodes, choose, Modifier.weight(1f).onFocusChanged { inSeasons = it.hasFocus })
    }
    Box(Modifier.fillMaxWidth().height(SheetCard.height(LocalDensity.current))) {
        if (items.isNotEmpty()) key(episodes?.loadedSeasonId) { // Another season starts at its own first card
            val first = items.indexOfFirst { it.id == plays.id }.coerceAtLeast(0)
            CardRow(cards, SheetCard, remote, { play(items[it].id) }, Modifier.startFocus { inSeasons }, first, SheetMargin)
        }
        if (episodes == null && error != null) {
            Label(stringResource(error.text()), TextStyles.Body, Colors.Label, modifier = Modifier.padding(horizontal = SheetMargin))
        }
    }
}

private fun card(episode: Item, plays: Item, position: Duration, resources: Resources): CardContent {
    val texts = ItemFormatter(resources)
    val current = episode.id == plays.id
    val now = if (current) episode.copy(position = position.toJavaDuration()) else episode // The server knows where it was a while ago

    return CardContent(
        episode.id,
        texts.episodeTitle(episode),
        joinParts(resources.getString(Shared.string.player_playing).takeIf { current }, texts.remainingDuration(now)),
        episode.backdrop,
        watched = episode.watched,
        progress = now.progress(),
        current = current,
    )
}
