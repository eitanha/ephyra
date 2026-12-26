package ephyra.tv.details

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.shared.R as Shared
import ephyra.shared.features.details.DetailsFormatter
import ephyra.shared.features.details.DetailsPage
import ephyra.shared.images.logoRequest
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.ProgressBar
import ephyra.shared.ui.components.TitleLogo
import ephyra.shared.ui.format.isStarted
import ephyra.shared.ui.format.progress
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.GlassButton
import ephyra.tv.components.IconButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.rememberParts

private val LogoSize = DpSize(360.dp, 140.dp)
private val SeriesLogoSize = DpSize(142.dp, 55.dp)

/** The logo in it, to load ahead */
fun Context.topLogo(item: Item, density: Density) =
    item.logo?.let { logoRequest(it, if (item.kind == Kind.EPISODE) SeriesLogoSize else LogoSize, density) }

/**
 * What the item is, and its buttons. It ends at the same height for every item of a kind, however long its texts are.
 * [row] is for its two rows that the remote goes through.
 */
@Composable
fun Top(
    page: DetailsPage,
    texts: DetailsFormatter,
    choose: DetailsChoices,
    play: () -> Unit,
    open: (ItemId) -> Unit,
    row: (Int) -> Modifier,
) {
    val item = page.details.item
    val file = page.media

    Column(
        Modifier.fillMaxHeight().padding(start = 48.dp, bottom = if (item.kind == Kind.MOVIE) 27.dp else 30.dp).width(430.dp),
        Arrangement.spacedBy(if (item.kind == Kind.EPISODE) 9.dp else 10.dp, Alignment.Bottom),
    ) {
        if (item.kind == Kind.EPISODE) EpisodeNames(item) else ItemName(item)
        Facts(texts.facts(page.details), page.details.score?.let(texts::score))
        item.overview?.let { Label(it, TextStyles.Description, Colors.Description, maxLines = 3) }
        TopButtons(page, texts, choose.mark, play, open, row(0).padding(start = 4.dp, top = 6.dp))
        if (file != null) MediaRow(page.details.versions, file, choose, row(1).padding(top = 4.dp))
    }
}

@Composable
private fun ItemName(item: Item) = TitleLogo(item.name, item.logo, LogoSize, TextStyles.DetailsTitle, Modifier.padding(bottom = 6.dp))

@Composable
private fun EpisodeNames(item: Item) {
    item.seriesName?.let { TitleLogo(it, item.logo, SeriesLogoSize, TextStyles.SeriesName, color = Colors.Description) }
    Label(item.name, TextStyles.EpisodeTitle, Colors.Text, maxLines = 2, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Facts(facts: String, score: String?) = Row(verticalAlignment = Alignment.CenterVertically) {
    Label(if (score == null || facts.isEmpty()) facts else "$facts · ", TextStyles.Facts, Colors.Label, maxLines = 1)
    if (score == null) return@Row

    Icon(Shared.drawable.ic_star, Colors.Label)
    Label(score, TextStyles.Facts, Colors.Label, maxLines = 1, modifier = Modifier.padding(start = 3.dp))
}

@Composable
private fun TopButtons(
    page: DetailsPage,
    texts: DetailsFormatter,
    mark: (Mark) -> Unit,
    play: () -> Unit,
    open: (ItemId) -> Unit,
    modifier: Modifier,
) {
    val item = page.details.item
    val next = page.playItem
    val series = item.seriesId
    val parts = rememberParts(first = if (next == null) 1 else 0)

    with(parts) {
        Row(
            modifier.wrapContentWidth(Alignment.Start, unbounded = true).parts(),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            if (next != null) PrimaryButton(texts.playButton(item, next), play, Shared.drawable.ic_play, Modifier.part(0).padding(end = 4.dp))
            IconButton(
                Shared.drawable.ic_check,
                stringResource(if (item.watched) Shared.string.details_watched else Shared.string.details_mark_watched),
                press = { mark(Mark.Watched(!item.watched)) },
                on = item.watched,
                modifier = Modifier.part(1),
            )
            IconButton(
                Shared.drawable.ic_heart,
                stringResource(if (item.favorite) Shared.string.details_favorite else Shared.string.details_mark_favorite),
                press = { mark(Mark.Favorite(!item.favorite)) },
                on = item.favorite,
                modifier = Modifier.part(2),
            )
            if (series != null) GlassButton(stringResource(Shared.string.details_series), { open(series) }, modifier = Modifier.part(3))
            if (next != null && next.isStarted) Progress(next, texts.progress(item, next))
        }
    }
}

@Composable
private fun Progress(item: Item, text: String) {
    Column(Modifier.padding(start = 6.dp), Arrangement.spacedBy(6.dp)) {
        ProgressBar(item.progress(), Modifier.size(120.dp, 2.5.dp))
        Label(text, TextStyles.Status, Colors.Label, maxLines = 1)
    }
}
