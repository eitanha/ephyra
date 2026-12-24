package ephyra.tv.browse

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import ephyra.tv.components.CardLook
import ephyra.tv.components.Shapes

private val Pictures = List(2 * COLUMNS) { number ->
    val left = 48.dp + 125.67.dp * (number % COLUMNS)
    val top = GridTop + LineStep * (number / COLUMNS)
    DpRect(left, top, left + CardLook.Poster.picture.width, top + CardLook.Poster.picture.height)
}
private val Lines = Pictures.flatMap {
    listOf(
        DpRect(it.left, it.bottom + 9.dp, it.left + 80.dp, it.bottom + 19.dp),
        DpRect(it.left, it.bottom + 24.dp, it.left + 50.dp, it.bottom + 32.dp),
    )
}

/** The posters while they load */
@Composable
fun PosterShapes() = Shapes(Lines, Pictures)
