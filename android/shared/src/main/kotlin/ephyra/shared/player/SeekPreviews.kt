package ephyra.shared.player

import coil3.Image
import ephyra.core.MediaVersion
import ephyra.core.VideoPreviews
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.transformLatest

/** The picture of one moment, which is a [part] of a sheet. Without one it still loads */
data class Preview(val part: Part? = null) {
    /** In pixels of the [sheet] */
    data class Part(val sheet: Image, val left: Int, val top: Int, val width: Int, val height: Int)
}

/**
 * Finds the pictures that show where the user seeks to. They are drawn [drawnWidth] pixels wide. [load] gets one sheet of them, or
 * null when that fails, and is quick for one it had shortly before. [download] only stores a sheet on the device.
 *
 * While a key is held, the mark needs another sheet about every second. So a sheet is ready before the mark gets there.
 */
class SeekPreviews(
    private val drawnWidth: Int,
    private val download: suspend (VideoPreviews, number: Int) -> Unit,
    private val load: suspend (VideoPreviews, number: Int) -> Image?,
) {
    private class Place(val sheet: Int, val column: Int, val row: Int)
    private class Sheet(val number: Int, val image: Image?)

    /** Follows the [mark] on the bar, which is null while the user does not seek. Null means that there is no picture */
    fun of(version: MediaVersion, mark: Flow<Long?>): Flow<Preview?> {
        val previews = version.previews.best() ?: return flowOf(null)
        val places = mark.map { ms -> ms?.let { previews.place(it) } }

        return combine(places, sheets(previews, places), ::Pair)
            .runningFold(null as Preview?) { last, (place, sheet) ->
                when {
                    place == null -> null
                    sheet?.number == place.sheet -> sheet.image?.let { Preview(previews.cut(it, place)) }
                    else -> last ?: Preview() // The last picture stays until the next sheet is there
                }
            }.distinctUntilChanged()
    }

    /**
     * Gets everything for a film that plays: all sheets are stored, and the one for its [position] is loaded. Then the first picture
     * is there as soon as the user seeks. It goes on for as long as the film plays.
     */
    suspend fun prepare(version: MediaVersion, position: Flow<Long>) {
        val previews = version.previews.best() ?: return
        val current = position.map { previews.place(it).sheet }.distinctUntilChanged()

        load(previews, current.first())
        previews.sheets.forEach { download(previews, it) }
        current.collect { load(previews, it) }
    }

    /** The one at the mark, and then the ones beside it, for when the mark gets there */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun sheets(previews: VideoPreviews, places: Flow<Place?>): Flow<Sheet?> = places
        .map { it?.sheet }
        .distinctUntilChanged()
        .transformLatest { number ->
            emit(number?.let { Sheet(it, load(previews, it)) })
            if (number != null) listOf(number + 1, number - 1).filter { it in previews.sheets }.forEach { load(previews, it) }
        }
        .onStart { emit(null) }

    /** The sharpest that is not wider than it is drawn. A wider one only takes memory */
    private fun List<VideoPreviews>.best() = lastOrNull { it.width.toInt() <= drawnWidth } ?: firstOrNull()

    /** How many pictures are on one */
    private val VideoPreviews.onSheet get() = (columns * rows).toInt()

    private val VideoPreviews.sheets get() = 0..(count.toInt() - 1) / onSheet

    private fun VideoPreviews.place(ms: Long): Place {
        val number = (ms / intervalMs.toLong()).coerceIn(0, count.toLong() - 1).toInt()
        val index = number % onSheet
        return Place(number / onSheet, index % columns.toInt(), index / columns.toInt())
    }

    /** By the width of the sheet, since it can be loaded smaller than it is, and the last one can have fewer rows */
    private fun VideoPreviews.cut(sheet: Image, place: Place): Preview.Part {
        val one = sheet.width / columns.toInt()
        val high = one * height.toInt() / width.toInt()
        return Preview.Part(sheet, place.column * one, place.row * high, one, high)
    }
}
