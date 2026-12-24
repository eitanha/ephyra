package ephyra.tv.home

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import coil3.imageLoader
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.toBitmap
import coil3.transform.Transformation
import ephyra.core.Image
import ephyra.core.Item
import ephyra.shared.pictures.Background
import ephyra.tv.components.ItemTexts
import ephyra.tv.components.progress
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.Shade
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.request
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
    private val texts: ItemTexts,
) {
    /** A row's title. The biggest it gets is as big as it is measured */
    suspend fun rowTitle(text: String) = withContext(Background) {
        TextPicture(measure(text, TextStyles.SectionTitle.copy(color = Colors.Text), lines = 1))
    }

    /** Fills [parts] in, one after the other */
    suspend fun make(parts: HomeCardParts, withProgress: Boolean) = withContext(Background) {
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
            launch { parts.picture = picture(parts.ground, card.item) }
        }
    }

    /** Its logo. Without one, its title */
    private suspend fun brand(parts: HomeCardParts, item: Item) {
        parts.logo = item.logo?.let { load(it, OpenLogoBox) }
        if (parts.logo == null) parts.title = title(texts.title(item))
    }

    private fun title(text: String) = CardTitle(
        narrow = title(text, TextStyles.CardTitle, 84.dp),
        open = title(text, TextStyles.OpenCardTitle, 140.dp),
    )

    private suspend fun picture(ground: Ground, item: Item) = when (ground) {
        Ground.Backdrop -> item.backdrop?.let { load(it, OpenCard, UnderLogo) }
        Ground.Poster -> item.poster?.let { load(it, DpSize(CardWidth, CardHeight), Poster) }
        Ground.Plain -> null
    }

    private suspend fun load(image: Image, size: DpSize, vararg changes: Transformation): ImageBitmap? {
        val pixels = with(density) {
            IntSize((size.width.toPx() * CurrentScale).roundToInt(), (size.height.toPx() * CurrentScale).roundToInt())
        }
        val request = context.request(image, pixels).transformations(*changes).build()
        return (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
    }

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

@Composable
fun rememberStudio(): Studio {
    val context = LocalContext.current.applicationContext
    val resources = LocalResources.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0) // Its cache is not made for several threads

    return remember(context, resources, density, measurer) { Studio(context, density, measurer, ItemTexts(resources)) }
}
