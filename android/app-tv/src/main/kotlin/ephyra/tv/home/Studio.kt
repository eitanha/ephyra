package ephyra.tv.home

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.ContentScale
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
import coil3.request.ImageRequest
import coil3.transform.Transformation
import ephyra.core.Image
import ephyra.core.Item
import ephyra.shared.look.Colors
import ephyra.shared.look.load
import ephyra.shared.look.request
import ephyra.shared.pictures.Background
import ephyra.shared.texts.ItemTexts
import ephyra.shared.texts.progress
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
            launch { parts.picture = picture(card.item)?.load() }
        }
    }

    /** Its logo. Without one, its title */
    private suspend fun brand(parts: HomeCardParts, item: Item) {
        parts.logo = item.logo?.let { request(it, OpenLogoBox, ContentScale.Fit).load() }
        if (parts.logo == null) parts.title = title(texts.title(item))
    }

    private fun title(text: String) = CardTitle(
        narrow = title(text, TextStyles.CardTitle, 84.dp),
        open = title(text, TextStyles.OpenCardTitle, 140.dp),
    )

    /** What asks Coil for the picture behind the logo or the title. Null when there is none */
    fun picture(item: Item) = when (item.ground) {
        Ground.Backdrop -> item.backdrop?.let { request(it, OpenCard, change = UnderLogo) }
        Ground.Poster -> item.poster?.let { request(it, DpSize(CardWidth, CardHeight), change = Poster) }
        Ground.Plain -> null
    }

    private fun request(image: Image, size: DpSize, scale: ContentScale = ContentScale.Crop, change: Transformation? = null): ImageRequest {
        val pixels = with(density) {
            IntSize((size.width.toPx() * CurrentScale).roundToInt(), (size.height.toPx() * CurrentScale).roundToInt())
        }
        return context.request(image, pixels, scale, change)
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
