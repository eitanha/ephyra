package ephyra.tv.browse

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.roundToIntSize
import coil3.imageLoader
import coil3.request.SuccessResult
import coil3.request.transformations
import coil3.size.Scale
import coil3.toBitmap
import ephyra.core.Image
import ephyra.core.Item
import ephyra.shared.pictures.Background
import ephyra.tv.components.PosterCorner
import ephyra.tv.components.PosterSize
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.request
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a poster shows. Each part is drawn once it is ready */
class PosterParts {
    var picture by mutableStateOf<ImageBitmap?>(null)
    var name by mutableStateOf<TextLayoutResult?>(null)
    var detail by mutableStateOf<TextLayoutResult?>(null)

    /** How many episodes are left */
    var unwatched by mutableStateOf<TextLayoutResult?>(null)
}

class LineParts(val line: GridLine) {
    var heading by mutableStateOf<TextLayoutResult?>(null)
    val posters = line.items.map { PosterParts() }
    var job: Job? = null

    /** Everything that could be loaded is there */
    var done by mutableStateOf(false)
}

/** Has the pictures and texts of the lines near the screen. The rest of the grid takes no memory */
class GridParts(private val studio: PosterStudio, private val scope: CoroutineScope) {
    private val ready = mutableStateMapOf<Int, LineParts>()

    operator fun get(line: Int) = ready[line]

    /** Has these lines ready, and drops all others */
    fun prepare(lines: List<GridLine>, near: IntRange) {
        val gone = ready.filter { (number, parts) -> number !in near || parts.line != lines.getOrNull(number) }
        for ((number, parts) in gone) {
            parts.job?.cancel()
            ready -= number
        }
        for (number in near) if (number !in ready) ready[number] = make(lines[number])
    }

    private fun make(line: GridLine) = LineParts(line).also { parts ->
        parts.job = scope.launch { studio.make(parts) }
    }
}

/** Makes what the posters show, away from the main thread, so it cannot hold up a frame */
class PosterStudio(
    private val context: Context,
    private val density: Density,
    private val measurer: TextMeasurer,
    private val texts: BrowseTexts,
) {
    /** The texts first, since they are quick */
    suspend fun make(parts: LineParts) = withContext(Background) {
        parts.heading = parts.line.heading?.let { measure(it, TextStyles.YearHeading) }
        parts.line.items.zip(parts.posters).forEach { (item, poster) -> write(poster, item) }
        coroutineScope {
            parts.line.items.zip(parts.posters).forEach { (item, poster) ->
                launch { poster.picture = item.poster?.let { load(it) } }
            }
        }
        parts.done = true
    }

    private fun write(poster: PosterParts, item: Item) {
        poster.name = measure(item.name, TextStyles.CardName)
        poster.detail = measure(texts.card(item), TextStyles.CardLine)
        poster.unwatched = item.unwatched?.takeIf { it > 0u }?.let { measure("$it", TextStyles.Badge) }
    }

    private suspend fun load(image: Image): ImageBitmap? {
        val pixels = with(density) { PosterSize.toSize().roundToIntSize() }
        val request = context.request(image, pixels).scale(Scale.FILL).transformations(Poster).build()
        return (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
    }

    private fun measure(text: String, style: TextStyle) = measurer.measure(
        text,
        style,
        TextOverflow.Ellipsis,
        maxLines = 1,
        constraints = Constraints(maxWidth = with(density) { PosterSize.width.roundToPx() }),
    )
}

private val Poster = Cropped("poster in a grid", corner = PosterCorner / PosterSize.width)
