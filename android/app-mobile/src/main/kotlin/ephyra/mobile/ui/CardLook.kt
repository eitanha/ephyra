package ephyra.mobile.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import coil3.transform.Transformation

/** How the cards of a list look, which all have a [picture] of the same size. [change] is made to each picture once, when it loads */
class CardLook(val picture: DpSize, val title: TextStyle, val change: Transformation? = null) {
    /** The same, as wide as this */
    fun of(width: Dp) = CardLook(DpSize(width, width * (picture.height / picture.width)), title, change)
}

fun posterLook(width: Dp, title: TextStyle) = CardLook(DpSize(width, width * 1.5f), title)
fun wideLook(width: Dp, title: TextStyle) = CardLook(DpSize(width, width * 9 / 16), title)
