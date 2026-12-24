package ephyra.tv.components

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.transform.Transformation
import ephyra.core.Image
import ephyra.shared.look.Cropped
import ephyra.shared.texts.progress
import ephyra.tv.ui.TextStyles

private val Corner = 6.dp

/** What a card shows. Only what it has is drawn */
data class CardContent(
    val id: String,
    val title: String,
    val detail: String,
    val picture: Image?,
    /** In the place of a missing picture of a person */
    val initials: String? = null,
    /** What it is about, in two lines. Only for a [CardLook] that has room for it */
    val about: String? = null,
    /** How many episodes are left */
    val unwatched: Int = 0,
    val watched: Boolean = false,
    /** How much of it was watched, from 0 to 1 */
    val progress: Float = 0f,
    /** The page is about this one */
    val current: Boolean = false,
    /** OK plays it at once */
    val plays: Boolean = false,
)

/** How the cards of a list look. They are all the same size. [change] is made to each picture once, when it loads */
class CardLook(
    val picture: DpSize,
    val width: Dp = picture.width,
    val gap: Dp = 12.dp,
    val round: Boolean = false,
    val title: TextStyle = TextStyles.CardName,
    val detail: TextStyle = TextStyles.CardLine,
    val withAbout: Boolean = false,
    val change: Transformation = Cropped("card", corner = Corner / picture.width),
) {
    val corner = if (round) picture.width / 2 else Corner

    /** With its texts: Android does not draw a shortened text that is outside its layer */
    fun height(density: Density) = aboutTop(density) + if (withAbout) with(density) { TextStyles.CardText.lineHeight.toDp() * 2 } else 0.dp

    fun detailTop(density: Density) = picture.height + 8.dp + with(density) { title.lineHeight.toDp() }
    fun aboutTop(density: Density) = detailTop(density) + with(density) { detail.lineHeight.toDp() } + if (withAbout) 4.dp else 0.dp

    companion object {
        /** A movie or a series */
        val Poster = CardLook(DpSize(110.dp, 165.dp))
    }
}
