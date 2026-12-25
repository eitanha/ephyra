package ephyra.mobile.details

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.request.ImageRequest
import ephyra.core.Image
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.Mark
import ephyra.mobile.components.Backdrop
import ephyra.mobile.components.ButtonSize
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.IconButton
import ephyra.mobile.components.PrimaryButton
import ephyra.mobile.components.backdrop
import ephyra.mobile.components.glass
import ephyra.mobile.ui.Cropped
import ephyra.mobile.ui.Shade
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.windowSize
import ephyra.shared.R as Shared
import ephyra.shared.details.DetailsPage
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.look.Name
import ephyra.shared.look.ProgressLine
import ephyra.shared.look.request
import ephyra.shared.texts.DetailsTexts
import ephyra.shared.texts.progress

/** What the item is, and its buttons, at the bottom of its picture or at the left of a wide one */
@Composable
fun Top(page: DetailsPage, texts: DetailsTexts, actions: DetailsActions) = TopFrame(page.details.item) {
    val item = page.details.item

    Names(item)
    Facts(texts.facts(page.details), page.details.score?.let(texts::score))
    if (isWide()) {
        Overview(item)
        WideButtons(page, texts, actions)
    } else {
        PhoneButtons(page, texts, actions)
        Overview(item, Modifier.padding(top = 8.dp))
    }
    page.file?.let { MediaChips(page.details.versions, it, actions, Modifier.padding(top = 4.dp)) }
}

/** Most of the screen, so that the first section looks in below it, and higher when the texts need more. Without an [item] it has no picture */
@Composable
fun TopFrame(item: Item?, content: @Composable ColumnScope.() -> Unit) {
    val wide = isWide()
    val window = windowSize()
    val height = topHeight(window)

    Box {
        item?.backdrop?.let {
            val (shades, size) = item.behind(window)
            Backdrop(it, size, shades, Modifier.align(Alignment.TopCenter).size(size))
        }
        Column(
            Modifier.heightIn(min = height).padding(sideEdges()).statusBarsPadding().padding(top = 72.dp).then(if (wide) Modifier.width(560.dp) else Modifier.fillMaxWidth()),
            Arrangement.spacedBy(if (wide) 16.dp else 12.dp, Alignment.Bottom),
            content = content,
        )
    }
}

private fun topHeight(window: DpSize) =
    if (window.isWide) (window.height * .8f).coerceAtMost(720.dp) else (window.height * .87f).coerceAtMost(760.dp)

/** How its picture is cut, and how big it is. On a phone a movie shows more of its text, and a series more of its picture */
private fun Item.behind(window: DpSize): Pair<Cropped, DpSize> {
    val height = topHeight(window)
    return when {
        window.isWide -> Wide to DpSize(window.width, height)
        kind == Kind.SERIES -> Series to DpSize(window.width, height)
        else -> Movie to DpSize(window.width, height * .68f)
    }
}

/** What it shows of the server's pictures, to load ahead */
fun Context.topPictures(item: Item, window: DpSize, density: Density): List<ImageRequest> {
    val (shades, size) = item.behind(window)
    val logo = if (item.kind == Kind.EPISODE) SeriesLogoSize else LogoSize

    return listOfNotNull(
        item.backdrop?.let { backdrop(it, size, shades, density) },
        item.logo?.let { request(it, logo.of(window.isWide), density, ContentScale.Fit) },
    )
}

private val Wide = Cropped("details, wide", Shade(across = true, 0f to .94f, .32f to .7f, .62f to 0f), Shade(across = false, .55f to 0f, 1f to 1f), show = .25f)
private val Series = Cropped("details, series", Shade(across = false, 0f to .5f, .14f to 0f, .42f to 0f, .68f to .86f, 1f to 1f))
private val Movie = Cropped("details, movie", Shade(across = false, 0f to .5f, .14f to 0f, .3f to 0f, .66f to .8f, 1f to 1f))

/** An episode has its series over it */
@Composable
private fun Names(item: Item) {
    val wide = isWide()
    val title = if (wide) TextStyles.LargeItemTitle else TextStyles.DetailsTitle

    if (item.kind != Kind.EPISODE) return Name(item.name, item.logo, LogoSize.of(wide), title)

    item.series?.let { Name(it, item.logo, SeriesLogoSize.of(wide), TextStyles.SeriesName, color = Colors.Description) }
    Label(item.name, title, Colors.Text, lines = 3, Modifier.semantics { heading() })
}

class ForScreens(val phone: DpSize, val wide: DpSize) {
    fun of(isWide: Boolean) = if (isWide) wide else phone
}

val LogoSize = ForScreens(DpSize(310.dp, 120.dp), DpSize(400.dp, 155.dp))
private val SeriesLogoSize = ForScreens(DpSize(170.dp, 66.dp), DpSize(200.dp, 78.dp))

@Composable
private fun Facts(facts: String, score: String?) {
    val style = if (isWide()) TextStyles.LargeFacts else TextStyles.Facts

    FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
        Label(if (score == null || facts.isEmpty()) facts else "$facts · ", style, Colors.Label)
        if (score != null) Row(Modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Icon(Shared.drawable.ic_star, Colors.Label, Modifier.size(12.dp))
            Label(score, style, Colors.Label, lines = 1)
        }
    }
}

@Composable
private fun Overview(item: Item, modifier: Modifier = Modifier) {
    item.overview?.let { Label(it, if (isWide()) TextStyles.Overview else TextStyles.Body, Colors.Description, modifier = modifier) }
}

@Composable
private fun PhoneButtons(page: DetailsPage, texts: DetailsTexts, actions: DetailsActions) {
    val item = page.details.item
    val next = page.play

    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
        if (next != null) Play(page, next, texts, actions, ButtonSize.Medium, Modifier.weight(1f).heightIn(min = 48.dp))
        Marks(item, actions.mark, side = 48.dp)
    }
    if (next != null && next.positionMs > 0UL) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressLine(next.progress(), Modifier.weight(1f).height(4.dp))
            Left(next, withName = item.kind == Kind.SERIES, texts)
        }
    }
    item.seriesId?.let { SeriesButton(it, actions, ButtonSize.Medium, Modifier.fillMaxWidth().heightIn(min = 48.dp)) }
}

/** A long name ends in "…", and never what is left */
@Composable
private fun Left(next: Item, withName: Boolean, texts: DetailsTexts) {
    val left = texts.left(next).orEmpty()

    Row(Modifier.widthIn(max = 220.dp)) {
        if (withName) Label(next.name, TextStyles.Facts, Colors.Label, lines = 1, Modifier.weight(1f, fill = false))
        Label(if (withName) " · $left" else left, TextStyles.Facts, Colors.Label, lines = 1)
    }
}

/** What does not fit in the line goes to the next one */
@Composable
private fun WideButtons(page: DetailsPage, texts: DetailsTexts, actions: DetailsActions) {
    val item = page.details.item
    val next = page.play

    FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (next != null) Play(page, next, texts, actions, ButtonSize.Large)
        Marks(item, actions.mark, side = 52.dp)
        item.seriesId?.let { SeriesButton(it, actions, ButtonSize.Large) }
        if (next != null && next.positionMs > 0UL) {
            Column(Modifier.padding(start = 8.dp), Arrangement.spacedBy(8.dp)) {
                ProgressLine(next.progress(), Modifier.size(150.dp, 4.dp))
                Label(texts.progress(item, next), TextStyles.Facts, Colors.Label, lines = 1)
            }
        }
    }
}

@Composable
private fun Play(page: DetailsPage, next: Item, texts: DetailsTexts, actions: DetailsActions, size: ButtonSize, modifier: Modifier = Modifier) =
    PrimaryButton(texts.play(page.details.item, next), { actions.play(page.choice()) }, Shared.drawable.ic_play, size, modifier)

@Composable
private fun SeriesButton(series: String, actions: DetailsActions, size: ButtonSize, modifier: Modifier = Modifier) =
    GlassButton(stringResource(Shared.string.details_series), { actions.openInSeries(series) }, size = size, modifier = modifier)

@Composable
private fun Marks(item: Item, mark: (Mark) -> Unit, side: Dp) {
    IconButton(
        Shared.drawable.ic_check,
        stringResource(if (item.watched) Shared.string.details_watched else Shared.string.details_mark_watched),
        { mark(Mark.Watched(!item.watched)) },
        Modifier.glass(on = item.watched),
        side,
        iconSide = 20.dp,
    )
    IconButton(
        Shared.drawable.ic_heart,
        stringResource(if (item.favorite) Shared.string.details_favorite else Shared.string.details_mark_favorite),
        { mark(Mark.Favorite(!item.favorite)) },
        Modifier.glass(on = item.favorite),
        side,
        iconSide = 20.dp,
    )
}
