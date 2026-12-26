package ephyra.tv.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import ephyra.core.Image
import ephyra.shared.images.IMAGE_DISPATCHER
import ephyra.shared.images.imageRequest
import ephyra.shared.images.loadBitmap
import ephyra.tv.ui.TextStyles
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What is ready of a card. The texts come together, because each change draws the card again */
class CardParts(val card: CardContent) {
    var picture by mutableStateOf<ImageBitmap?>(null)
    var texts by mutableStateOf<CardTexts?>(null)
}

class CardTexts(
    val title: TextLayoutResult,
    val detail: TextLayoutResult,
    val about: TextLayoutResult?,
    val initials: TextLayoutResult?,
    val unwatched: TextLayoutResult?,
)

/** Makes what cards show, away from the main thread, so it cannot hold up a frame */
class CardStudio(private val context: Context, private val density: Density, private val measurer: TextMeasurer) {

    /** The texts first, since they are quick */
    suspend fun make(cards: List<CardParts>, look: CardLook) = withContext(IMAGE_DISPATCHER) {
        for (parts in cards) parts.texts = write(parts.card, look)
        coroutineScope {
            for (parts in cards) launch { parts.picture = parts.card.picture?.let { context.cardPicture(it, look, density).loadBitmap() } }
        }
    }

    /** Null when [text] is */
    suspend fun heading(text: String?, style: TextStyle) = withContext(IMAGE_DISPATCHER) { text?.let { measure(it, style) } }

    private fun write(card: CardContent, look: CardLook) = CardTexts(
        title = measure(card.title, look.title, look),
        detail = measure(card.detail, look.detail, look),
        about = card.about?.takeIf { look.withAbout }?.let { measure(it, TextStyles.CardText, look, lines = 2) },
        initials = card.initials?.let { measure(it, TextStyles.PersonInitials) },
        unwatched = card.unwatched.takeIf { it > 0 }?.let { measure("$it", TextStyles.Badge) },
    )

    private fun measure(text: String, style: TextStyle, look: CardLook? = null, lines: Int = 1): TextLayoutResult {
        val space = if (look == null) Constraints() else Constraints.fixedWidth(with(density) { look.width.roundToPx() })
        return measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = lines, constraints = space)
    }
}

/** What asks Coil for the picture on a card */
fun Context.cardPicture(image: Image, look: CardLook, density: Density) = imageRequest(image, look.picture, density, transformation = look.change)

@Composable
fun rememberCardStudio(): CardStudio {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0) // Its cache is not made for several threads

    return remember(context, density, measurer) { CardStudio(context, density, measurer) }
}
