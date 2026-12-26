package ephyra.mobile.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Image
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.mobile.components.SeasonChips
import ephyra.mobile.components.WatchedSign
import ephyra.mobile.components.WideCard
import ephyra.mobile.components.lineAroundPicture
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.features.SeasonEpisodes
import ephyra.shared.features.UiState
import ephyra.shared.features.player.NowPlaying
import ephyra.shared.features.player.currentIndex
import ephyra.shared.features.player.progress
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.formatTimestamp
import ephyra.shared.ui.format.isStarted
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.format.progress
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors
import kotlin.time.toJavaDuration
import kotlin.time.toKotlinDuration

/** The chapters of a movie, which start at the one that plays */
@Composable
fun ChaptersList(now: NowPlaying, controls: ControlsState) {
    val chapters = now.chapters
    val position = remember { controls.position } // As it was when it opened, so that the cards do not change all the time
    val current = chapters.currentIndex(position)

    Column(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(16.dp)) {
        Header(stringResource(Shared.string.details_chapters)) { Name(now.item.name) }
        Cards(chapters, current) { index, chapter ->
            PlayerCard(
                chapter.image,
                chapter.name,
                formatTimestamp(chapter.start.toKotlinDuration(), withHours = true),
                watched = if (index == current) chapters.progress(index, position, controls.length) else 0f,
                plays = index == current,
                isWatched = false,
            ) { controls.playFrom(chapter.start.toKotlinDuration()) }
        }
    }
}

/** The seasons of the series, and the episodes of one of them. It starts at the one that [plays] */
@Composable
fun EpisodesList(
    state: UiState<SeasonEpisodes>,
    plays: Item,
    controls: ControlsState,
    choose: (ItemId) -> Unit,
    play: (ItemId) -> Unit,
) {
    val (episodes, error) = state
    val items = episodes?.episodes.orEmpty()
    val position = remember { controls.position.toJavaDuration() }
    val resources = LocalResources.current
    val texts = remember(resources) { ItemFormatter(resources) }

    Column(Modifier.padding(bottom = 10.dp).heightIn(min = playerSizes().card), Arrangement.spacedBy(16.dp)) {
        Header(stringResource(Shared.string.details_episodes)) {
            if (episodes == null) Spacer(Modifier) else SeasonChips(episodes, choose)
        }
        key(episodes?.loadedSeasonId) { // Another season starts at its own first card
            Cards(items, items.indexOfFirst { it.id == plays.id }.coerceAtLeast(0)) { _, episode ->
                val isCurrent = episode.id == plays.id
                val shown = if (isCurrent) episode.copy(position = position) else episode // The server knows where it was a while ago

                PlayerCard(
                    episode.backdrop,
                    texts.episodeTitle(episode),
                    texts.remainingDuration(shown),
                    watched = if (shown.isStarted) shown.progress() else 0f,
                    plays = isCurrent,
                    isWatched = episode.watched,
                ) { if (isCurrent) controls.playFrom(null) else play(episode.id) }
            }
        }
        if (episodes == null && error != null) {
            Label(stringResource(error.text()), TextStyles.Body, Colors.Label, modifier = Modifier.padding(playerEdges()))
        }
    }
}

@Composable
private fun Header(title: String, beside: @Composable () -> Unit) {
    Row(Modifier.padding(playerEdges()).heightIn(min = 44.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
        Label(title, TextStyles.SectionTitle, Colors.Text, maxLines = 1, Modifier.semantics { heading() })
        beside()
    }
}

@Composable
private fun Name(text: String) = Label(text, TextStyles.PanelDetail, Colors.Detail, maxLines = 1)

@Composable
private fun <T> Cards(items: List<T>, first: Int, card: @Composable (Int, T) -> Unit) {
    LazyRow(state = rememberLazyListState(first), contentPadding = playerEdges(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(items) { index, item -> card(index, item) }
    }
}

/** An episode or a chapter. The one that [plays] says so, and has a line around it */
@Composable
private fun PlayerCard(
    picture: Image?,
    title: String,
    time: String?,
    watched: Float,
    plays: Boolean,
    isWatched: Boolean,
    open: () -> Unit,
) = WideCard(
    picture,
    title,
    joinParts(stringResource(Shared.string.player_playing).takeIf { plays }, time),
    open,
    sizes().wideCard.of(playerSizes().card),
    watched,
    modifier = if (plays) Modifier.padding(vertical = 4.dp).lineAroundPicture() else Modifier.padding(vertical = 4.dp),
) {
    if (isWatched) WatchedSign()
}
