package ephyra.mobile

import androidx.compose.ui.unit.Dp
import ephyra.core.Image
import ephyra.mobile.ui.CardLook

/** A row of [pictures]. It is [title] high above them, and [texts] below */
class PictureRow(val pictures: List<Image?>, val look: CardLook, val title: Dp, val texts: Dp, val opensAt: Int = 0)

/** Which of the [rows] have their pictures in the [window] when a page opens. The first starts at [top], and [between] is under each */
class RowsOnScreen(rows: List<PictureRow>, top: Dp, between: Dp, window: Dp) {
    private var end = top

    val shown = rows.takeWhile { row ->
        val shows = end + row.title < window
        end += row.title + row.look.picture.height + row.texts + between
        shows
    }

    /** Whether nothing of another row would be there */
    val isFull = end >= window
}
