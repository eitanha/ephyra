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
import ephyra.mobile.components.Chip
import ephyra.mobile.components.WatchedSign
import ephyra.mobile.components.WideCard
import ephyra.mobile.components.lineAroundPicture
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.core.UiState
import ephyra.shared.core.text
import ephyra.shared.details.Episodes
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.player.NowPlaying
import ephyra.shared.player.current
import ephyra.shared.player.progress
import ephyra.shared.texts.ItemTexts
import ephyra.shared.texts.clock
import ephyra.shared.texts.line
import ephyra.shared.texts.progress

/** The chapters of a movie, which start at the one that plays */
@Composable
fun ChaptersList(now: NowPlaying, controls: ControlsState) {
    val chapters = now.chapters
    val positionMs = remember { controls.positionMs } // As it was when it opened, so that the cards do not change all the time
    val current = chapters.current(positionMs)

    Column(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(16.dp)) {
        Header(stringResource(Shared.string.details_chapters)) { Name(now.item.name) }
        Cards(chapters, current) { index, chapter ->
            PlayerCard(
                chapter.picture,
                chapter.name,
                clock(chapter.startMs.toLong(), withHours = true),
                watched = if (index == current) chapters.progress(index, positionMs, controls.lengthMs) else 0f,
                plays = index == current,
                isWatched = false,
            ) { controls.playFrom(chapter.startMs.toLong()) }
        }
    }
}

/** The seasons of the series, and the episodes of one of them. It starts at the one that [plays] */
@Composable
fun EpisodesList(
    state: UiState<Episodes>,
    plays: Item,
    controls: ControlsState,
    choose: (ItemId) -> Unit,
    play: (ItemId) -> Unit,
) {
    val (episodes, error) = state
    val items = episodes?.items.orEmpty()
    val positionMs = remember { controls.positionMs.toULong() }
    val resources = LocalResources.current
    val texts = remember(resources) { ItemTexts(resources) }

    Column(Modifier.padding(bottom = 10.dp).heightIn(min = playerSizes().card), Arrangement.spacedBy(16.dp)) {
        Header(stringResource(Shared.string.details_episodes)) {
            if (episodes == null) Spacer(Modifier) else Seasons(episodes, choose)
        }
        key(items.firstOrNull()?.seasonId) { // Another season starts at its own first card
            Cards(items, items.indexOfFirst { it.id == plays.id }.coerceAtLeast(0)) { _, episode ->
                val isCurrent = episode.id == plays.id
                val shown = if (isCurrent) episode.copy(positionMs = positionMs) else episode // The server knows where it was a while ago

                PlayerCard(
                    episode.backdrop,
                    texts.episodeTitle(episode),
                    texts.time(shown),
                    watched = if (shown.positionMs > 0UL) shown.progress() else 0f,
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
private fun Seasons(episodes: Episodes, choose: (ItemId) -> Unit) {
    val current = episodes.seasons.indexOfFirst { it.id == episodes.current?.id }.coerceAtLeast(0)

    LazyRow(state = rememberLazyListState(current), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(episodes.seasons) { season -> Chip(season.name, on = season.id == episodes.current?.id, { choose(season.id) }) }
    }
}

@Composable
private fun Header(title: String, beside: @Composable () -> Unit) {
    Row(Modifier.padding(playerEdges()).heightIn(min = 44.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
        Label(title, TextStyles.SectionTitle, Colors.Text, lines = 1, Modifier.semantics { heading() })
        beside()
    }
}

@Composable
private fun Name(text: String) = Label(text, TextStyles.PanelDetail, Colors.Detail, lines = 1)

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
    line(stringResource(Shared.string.player_playing).takeIf { plays }, time),
    open,
    playerSizes().card,
    watched,
    modifier = if (plays) Modifier.padding(vertical = 4.dp).lineAroundPicture() else Modifier.padding(vertical = 4.dp),
) {
    if (isWatched) WatchedSign()
}
