package ephyra.shared.player

import coil3.Image
import ephyra.core.MediaVersion
import ephyra.core.VideoPreviews
import ephyra.shared.pictures.Sheet
import kotlin.math.abs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold

/** The [picture] of one moment. Without one it still loads */
data class Preview(val picture: Image? = null)

/**
 * Finds the pictures that show where the user seeks to. They are drawn [drawnWidth] pixels wide. [load] opens one sheet of them, or
 * gives null when that fails. [download] only stores it on the device, so that opening it is quick.
 */
class SeekPreviews(
    private val drawnWidth: Int,
    private val download: suspend (VideoPreviews, number: Int) -> Unit,
    private val load: suspend (VideoPreviews, number: Int) -> Sheet?,
) {
    private class Place(val sheet: Int, val column: Int, val row: Int)
    private class Shown(val number: Int?, val sheet: Sheet?, val preview: Preview?)

    /** Follows the [mark] on the bar, which is null while the user does not seek. Null means that there is no picture */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun of(version: MediaVersion, mark: Flow<Long?>): Flow<Preview?> {
        val previews = version.previews.best() ?: return flowOf(null)

        return mark.map { it != null }
            .distinctUntilChanged()
            .flatMapLatest { seeking -> if (seeking) pictures(previews, mark.filterNotNull()) else flowOf(null) }
    }

    /**
     * Stores all sheets, the ones closest to [positionMs] first. While a key is held, the mark needs another one about every second,
     * which is faster than some servers send them.
     */
    suspend fun prepare(version: MediaVersion, positionMs: Long) {
        val previews = version.previews.best() ?: return
        val current = previews.place(previews.number(positionMs)).sheet
        previews.sheets.sortedBy { abs(it - current) }.forEach { download(previews, it) }
    }

    /** The last one stays until the next is there. When the mark is faster than the pictures, some are left out */
    private fun pictures(previews: VideoPreviews, mark: Flow<Long>): Flow<Preview?> = mark
        .map { previews.number(it) }
        .distinctUntilChanged()
        .conflate()
        .runningFold(Shown(number = null, sheet = null, Preview())) { last, number ->
            val place = previews.place(number)
            val sheet = if (last.number == place.sheet) last.sheet else load(previews, place.sheet)
            Shown(place.sheet, sheet, sheet?.let { previews.cut(it, place) }?.let(::Preview))
        }
        .map { it.preview }

    /** The sharpest that is not wider than it is drawn. A wider one only takes longer */
    private fun List<VideoPreviews>.best() = lastOrNull { it.width.toInt() <= drawnWidth } ?: firstOrNull()

    /** How many pictures are on one */
    private val VideoPreviews.onSheet get() = (columns * rows).toInt()

    private val VideoPreviews.sheets get() = 0..(count.toInt() - 1) / onSheet

    /** Which picture shows this moment */
    private fun VideoPreviews.number(ms: Long) = (ms / intervalMs.toLong()).coerceIn(0, count.toLong() - 1).toInt()

    private fun VideoPreviews.place(number: Int): Place {
        val index = number % onSheet
        return Place(number / onSheet, index % columns.toInt(), index / columns.toInt())
    }

    private suspend fun VideoPreviews.cut(sheet: Sheet, place: Place) =
        sheet.cut(place.column * width.toInt(), place.row * height.toInt(), width.toInt(), height.toInt())
}
