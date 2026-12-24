package ephyra.tv.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.shared.details.Episodes
import ephyra.tv.R
import ephyra.tv.components.CardRow
import ephyra.tv.components.Chip
import ephyra.tv.components.ProgressLine
import ephyra.tv.components.Watched
import ephyra.tv.components.WideCard
import ephyra.tv.components.progress
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles

/**
 * The seasons of a series, and the episodes of one of them. The row opens at [next], the one that will play. On the page of an
 * episode, [page], that one has an outline. Its two rows are the seasons and the episodes.
 */
@Composable
fun EpisodesSection(
    episodes: Episodes,
    next: Item?,
    page: Item,
    texts: DetailsTexts,
    choose: (ItemId) -> Unit,
    open: (ItemId) -> Unit,
    row: (Int) -> Modifier,
    below: () -> Float,
) {
    val items = episodes.items.orEmpty()
    val first = items.indexOfFirst { it.id == next?.id }.coerceAtLeast(0)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Seasons(episodes, texts, choose, row(0))
        key(items.firstOrNull()?.seasonId) { // Another season starts at its own first card
            CardRow(items, row(1).heightIn(min = 180.dp), first) { episode, modifier ->
                EpisodeCard(episode, current = episode.id == page.id, texts, { open(episode.id) }, below, modifier)
            }
        }
    }
}

@Composable
private fun Seasons(episodes: Episodes, texts: DetailsTexts, choose: (ItemId) -> Unit, modifier: Modifier) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(stringResource(R.string.details_episodes))
        CardRow(
            episodes.seasons,
            modifier.weight(1f),
            first = episodes.seasons.indexOfFirst { it.id == episodes.current?.id }.coerceAtLeast(0),
            gap = 6.dp,
            edge = 16.dp,
        ) { season, chip ->
            Chip(season.name, { choose(season.id) }, on = season.id == episodes.current?.id, height = 26.dp, chip)
        }
        episodes.items?.let { Label(texts.count(it), TextStyles.Status, Colors.Secondary, lines = 1) }
    }
}

/** Its description only shows [below] the top of the page, where there is room for it */
@Composable
private fun EpisodeCard(
    episode: Item,
    current: Boolean,
    texts: DetailsTexts,
    open: () -> Unit,
    below: () -> Float,
    modifier: Modifier,
) {
    WideCard(
        episode.backdrop,
        200.dp,
        texts.episodeTitle(episode),
        texts.episodeDetail(episode, current),
        open,
        modifier,
        look = if (current) Modifier.drawBehind { outlined() } else Modifier,
        under = {
            Label(
                episode.overview.orEmpty(),
                TextStyles.CardText,
                Colors.Label,
                lines = 2,
                modifier = Modifier.padding(top = 4.dp).height(26.dp).graphicsLayer { alpha = below() },
            )
        },
    ) {
        if (episode.positionMs > 0UL) {
            ProgressLine(episode.progress(), Modifier.align(Alignment.BottomCenter).drawBehind { shade() }.padding(6.dp).fillMaxWidth())
        }
        if (episode.watched) Watched(Modifier.align(Alignment.TopEnd).padding(6.dp))
    }
}

/** Around the picture, with a gap */
private fun DrawScope.outlined() {
    val line = 1.dp.toPx()
    val corner = CornerRadius(7.5.dp.toPx())
    inset(-1.5.dp.toPx()) { drawRoundRect(Colors.Eyebrow, cornerRadius = corner, style = Stroke(line)) }
}

/** Behind the line at the bottom of a picture, which is much lower than the shade */
private fun DrawScope.shade() {
    val height = 45.dp.toPx()
    val top = size.height - height
    val corner = CornerRadius(6.dp.toPx())
    val path = Path().apply { addRoundRect(RoundRect(0f, top, size.width, size.height, bottomLeftCornerRadius = corner, bottomRightCornerRadius = corner)) }
    drawPath(path, Brush.verticalGradient(0f to Color.Transparent, 1f to Colors.Scrim, startY = top, endY = size.height))
}
