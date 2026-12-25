package ephyra.mobile

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import coil3.transform.Transformation
import ephyra.core.Image

/** A row of [pictures], each on a [card] of the same size. It is [title] high above them, and [texts] below */
class PictureRow(
    val pictures: List<Image?>,
    val card: DpSize,
    val title: Dp,
    val texts: Dp,
    val opensAt: Int = 0,
    val change: Transformation? = null,
)

/** Which of the [rows] have their pictures in the [window] when a page opens. The first starts at [top], and [between] is under each */
class RowsOnScreen(rows: List<PictureRow>, top: Dp, between: Dp, window: Dp) {
    private var end = top

    val shown = rows.takeWhile { row ->
        val shows = end + row.title < window
        end += row.title + row.card.height + row.texts + between
        shows
    }

    /** Whether nothing of another row would be there */
    val isFull = end >= window
}
