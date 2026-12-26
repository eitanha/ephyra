package ephyra.tv.home

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.shared.images.IMAGE_DISPATCHER
import ephyra.shared.images.imageRequest
import ephyra.shared.images.loadBitmap
import ephyra.shared.images.logoRequest
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.progress
import ephyra.shared.ui.theme.Colors
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.Shade
import ephyra.tv.ui.TextStyles
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The box a logo is fitted into, when the card is narrow and when it is open */
val LogoBox = DpSize(72.dp, 43.dp)
val OpenLogoBox = DpSize(92.dp, 55.dp)

private val OpenCard = DpSize(CardWidth + CardGrowth, CardHeight)

/** The lower part, for the logo */
private val UnderLogo = Cropped("card", Shade(across = false, .34f to 0f, .67f to .55f, 1f to .88f))
private val Poster = Cropped("poster")

/**
 * Makes what the cards show, away from the main thread, so it cannot hold up a frame. All of it is made for the current row, where the
 * cards are biggest.
 */
class Studio(
    private val context: Context,
    private val density: Density,
    private val measurer: TextMeasurer,
    private val texts: ItemFormatter,
) {
    /** A row's title. The biggest it gets is as big as it is measured */
    suspend fun rowTitle(text: String) = withContext(IMAGE_DISPATCHER) {
        TextPicture(measure(text, TextStyles.SectionTitle.copy(color = Colors.Text), lines = 1))
    }

    /** Fills [parts] in, one after the other */
    suspend fun make(parts: HomeCardParts, withProgress: Boolean) = withContext(IMAGE_DISPATCHER) {
        when (val card = parts.card) {
            is RowCard.Of -> make(parts, card, withProgress)
            RowCard.SeeAll -> parts.title = title(texts.seeAll)
        }
        parts.done = true
    }

    private suspend fun make(parts: HomeCardParts, card: RowCard.Of, withProgress: Boolean) {
        if (withProgress) parts.progress = progress(card.item)
        parts.about = about(card.about)
        coroutineScope {
            launch { brand(parts, card.item) }
            launch { parts.picture = context.homeCardPicture(card.item, density)?.loadBitmap() }
        }
    }

    /** Its logo. Without one, its title */
    private suspend fun brand(parts: HomeCardParts, item: Item) {
        parts.logo = item.logo?.let { context.logoRequest(it, OpenLogoBox.atBiggest(density)).loadBitmap() }
        if (parts.logo == null) parts.title = title(texts.title(item))
    }

    private fun title(text: String) = CardTitle(
        narrow = title(text, TextStyles.CardTitle, 84.dp),
        open = title(text, TextStyles.OpenCardTitle, 140.dp),
    )

    private fun progress(item: Item) =
        Progress(item.progress().takeIf { it > 0f }, measure(texts.progress(item), TextStyles.CardDetail, lines = 1))

    /** As wide as the open card */
    private fun about(item: Item) = About(
        facts = measure(texts.facts(item), TextStyles.Facts, lines = 1, OpenCard.width * CurrentScale),
        overview = measure(item.overview.orEmpty(), TextStyles.Body, lines = 2, OpenCard.width * CurrentScale),
    )

    private fun title(text: String, style: TextStyle, width: Dp): TextPicture {
        val exactly = Constraints.fixedWidth(with(density) { width.roundToPx() })
        val white = style.copy(color = Colors.Text)
        return TextPicture(measurer.measure(text, white, TextOverflow.Ellipsis, maxLines = 3, constraints = exactly), CurrentScale)
    }

    private fun measure(text: String, style: TextStyle, lines: Int, width: Dp = Dp.Infinity): TextLayoutResult {
        val space = if (width == Dp.Infinity) Constraints() else Constraints(maxWidth = with(density) { width.roundToPx() })
        return measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = lines, constraints = space)
    }
}

/** What asks Coil for the picture behind the logo or the title of a card. Null when there is none */
fun Context.homeCardPicture(item: Item, density: Density) = when (item.ground) {
    Ground.Backdrop -> item.backdrop?.let { imageRequest(it, OpenCard.atBiggest(density), transformation = UnderLogo) }
    Ground.Poster -> item.poster?.let { imageRequest(it, DpSize(CardWidth, CardHeight).atBiggest(density), transformation = Poster) }
    Ground.Plain -> null
}

/** In pixels, for the current row */
private fun DpSize.atBiggest(density: Density) =
    with(density) { IntSize((width.toPx() * CurrentScale).roundToInt(), (height.toPx() * CurrentScale).roundToInt()) }

@Composable
fun rememberStudio(): Studio {
    val context = LocalContext.current.applicationContext
    val resources = LocalResources.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0) // Its cache is not made for several threads

    return remember(context, resources, density, measurer) { Studio(context, density, measurer, ItemFormatter(resources)) }
}
