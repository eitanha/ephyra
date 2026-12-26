package ephyra.shared.features.player

import coil3.Image
import ephyra.core.MediaVersion
import ephyra.core.VideoPreviews
import ephyra.shared.images.ImageSheet
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold

/** The [image] of one moment. Without one it still loads */
data class SeekPreview(val image: Image? = null)

/**
 * Finds the pictures that show where the user seeks to. They are drawn [targetWidth] pixels wide. [loadSheet] opens one sheet of them, or
 * gives null when that fails. [downloadSheet] only stores it on the device, so that opening it is quick.
 */
class SeekPreviewLoader(
    private val targetWidth: Int,
    private val downloadSheet: suspend (VideoPreviews, index: Int) -> Unit,
    private val loadSheet: suspend (VideoPreviews, index: Int) -> ImageSheet?,
) {
    private class SheetPosition(val sheetIndex: Int, val column: Int, val row: Int)
    private class LoadedPreview(val sheetIndex: Int?, val sheet: ImageSheet?, val preview: SeekPreview?)

    /** Follows the [position] on the bar, which is null while the user does not seek. Null means that there is no picture */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun preview(version: MediaVersion, position: Flow<Duration?>): Flow<SeekPreview?> {
        val previews = version.previews.selectBest() ?: return flowOf(null)

        return position.map { it != null }
            .distinctUntilChanged()
            .flatMapLatest { isSeeking -> if (isSeeking) loadPreviews(previews, position.filterNotNull()) else flowOf(null) }
    }

    /**
     * Stores all sheets, the ones closest to [position] first. While a key is held, the mark needs another one about every second,
     * which is faster than some servers send them.
     */
    suspend fun downloadSheets(version: MediaVersion, position: Duration) {
        val previews = version.previews.selectBest() ?: return
        val current = previews.positionOf(previews.indexAt(position)).sheetIndex
        previews.sheetIndices.sortedBy { abs(it - current) }.forEach { downloadSheet(previews, it) }
    }

    /** The last one stays until the next is there. When the mark is faster than the pictures, some are left out */
    private fun loadPreviews(previews: VideoPreviews, position: Flow<Duration>): Flow<SeekPreview?> = position
        .map { previews.indexAt(it) }
        .distinctUntilChanged()
        .conflate()
        .runningFold(LoadedPreview(sheetIndex = null, sheet = null, SeekPreview())) { last, index ->
            val sheetPosition = previews.positionOf(index)
            val sheet = if (last.sheetIndex == sheetPosition.sheetIndex) last.sheet else loadSheet(previews, sheetPosition.sheetIndex)
            LoadedPreview(sheetPosition.sheetIndex, sheet, sheet?.let { previews.cut(it, sheetPosition) }?.let(::SeekPreview))
        }
        .map { it.preview }

    /** The sharpest that is not wider than it is drawn. A wider one only takes longer */
    private fun List<VideoPreviews>.selectBest() = lastOrNull { it.width.toInt() <= targetWidth } ?: firstOrNull()

    /** How many pictures are on one */
    private val VideoPreviews.imagesPerSheet get() = (columns * rows).toInt()

    private val VideoPreviews.sheetIndices get() = 0..(count.toInt() - 1) / imagesPerSheet

    /** Which picture shows this moment */
    private fun VideoPreviews.indexAt(position: Duration) = (position / interval.toKotlinDuration()).toInt().coerceIn(0, count.toInt() - 1)

    private fun VideoPreviews.positionOf(index: Int): SheetPosition {
        val indexOnSheet = index % imagesPerSheet
        return SheetPosition(index / imagesPerSheet, indexOnSheet % columns.toInt(), indexOnSheet / columns.toInt())
    }

    private suspend fun VideoPreviews.cut(sheet: ImageSheet, position: SheetPosition) =
        sheet.crop(position.column * width.toInt(), position.row * height.toInt(), width.toInt(), height.toInt())
}
