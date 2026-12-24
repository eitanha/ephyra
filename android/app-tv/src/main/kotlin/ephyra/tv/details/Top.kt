package ephyra.tv.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.shared.details.DetailsPage
import ephyra.tv.R
import ephyra.tv.components.GlassButton
import ephyra.tv.components.IconButton
import ephyra.tv.components.Name
import ephyra.tv.components.PrimaryButton
import ephyra.tv.components.ProgressLine
import ephyra.tv.components.progress
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Icon
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.rememberParts

private val LogoSize = DpSize(232.dp, 90.dp)
private val SeriesLogoSize = DpSize(103.dp, 40.dp)

/** What the item is, and its buttons. [row] is for its two rows that the remote goes through */
@Composable
fun Top(
    page: DetailsPage,
    texts: DetailsTexts,
    choose: DetailsChoices,
    play: () -> Unit,
    open: (ItemId) -> Unit,
    row: (Int) -> Modifier,
) {
    val item = page.details.item
    val file = page.file

    Column(Modifier.padding(start = 48.dp, top = 68.dp).width(430.dp), Arrangement.spacedBy(if (item.kind == Kind.EPISODE) 9.dp else 10.dp)) {
        if (item.kind == Kind.EPISODE) EpisodeNames(item) else ItemName(item)
        Facts(texts.facts(page.details), page.details.score?.let(texts::score))
        item.overview?.let { Label(it, TextStyles.Description, Colors.Description, lines = 3) }
        TopButtons(page, texts, choose.mark, play, open, row(0).padding(start = 4.dp, top = 6.dp))
        if (file != null) MediaRow(page.details.versions, file, choose, row(1).padding(top = 4.dp))
    }
}

@Composable
private fun ItemName(item: Item) = Box(Modifier.heightIn(min = LogoSize.height), Alignment.BottomStart) {
    Name(item.name, item.logo, LogoSize, TextStyles.FeaturedTitle)
}

@Composable
private fun EpisodeNames(item: Item) {
    Box(Modifier.height(SeriesLogoSize.height), Alignment.BottomStart) {
        item.series?.let { Name(it, item.logo, SeriesLogoSize, TextStyles.SeriesName, color = Colors.Description) }
    }
    Label(item.name, TextStyles.EpisodeTitle, Colors.Text, lines = 2, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Facts(facts: String, score: String?) = Row(verticalAlignment = Alignment.CenterVertically) {
    Label(if (score == null || facts.isEmpty()) facts else "$facts · ", TextStyles.Facts, Colors.Label, lines = 1)
    if (score == null) return@Row

    Icon(R.drawable.ic_star, Colors.Label)
    Label(score, TextStyles.Facts, Colors.Label, lines = 1, modifier = Modifier.padding(start = 3.dp))
}

@Composable
private fun TopButtons(
    page: DetailsPage,
    texts: DetailsTexts,
    mark: (Mark) -> Unit,
    play: () -> Unit,
    open: (ItemId) -> Unit,
    modifier: Modifier,
) {
    val item = page.details.item
    val next = page.play
    val series = item.seriesId
    val parts = rememberParts(first = if (next == null) 1 else 0)

    with(parts) {
        Row(
            modifier.wrapContentWidth(Alignment.Start, unbounded = true).parts(),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            if (next != null) PrimaryButton(texts.play(item, next), play, R.drawable.ic_play, Modifier.part(0).padding(end = 4.dp))
            IconButton(
                R.drawable.ic_check,
                stringResource(if (item.watched) R.string.details_watched else R.string.details_mark_watched),
                press = { mark(Mark.Watched(!item.watched)) },
                on = item.watched,
                modifier = Modifier.part(1),
            )
            IconButton(
                R.drawable.ic_heart,
                stringResource(if (item.favorite) R.string.details_favorite else R.string.details_mark_favorite),
                press = { mark(Mark.Favorite(!item.favorite)) },
                on = item.favorite,
                modifier = Modifier.part(2),
            )
            if (series != null) GlassButton(stringResource(R.string.details_series), { open(series) }, modifier = Modifier.part(3))
            if (next != null && next.positionMs > 0UL) Progress(next, texts.progress(item, next))
        }
    }
}

@Composable
private fun Progress(item: Item, text: String) {
    Column(Modifier.padding(start = 6.dp), Arrangement.spacedBy(6.dp)) {
        ProgressLine(item.progress(), Modifier.width(120.dp))
        Label(text, TextStyles.Status, Colors.Label, lines = 1)
    }
}
