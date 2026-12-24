package ephyra.tv.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Image
import ephyra.core.Item
import ephyra.tv.ui.Colors
import ephyra.tv.ui.FocusDrop
import ephyra.tv.ui.FocusRing
import ephyra.tv.ui.Label
import ephyra.tv.ui.Picture
import ephyra.tv.ui.TextStyles

val PosterSize = DpSize(110.dp, 165.dp)
val PosterCorner = 6.dp
private val Corner = PosterCorner

/** A movie or a series, by its poster. [detail] is the line under its name */
@Composable
fun PosterCard(item: Item, detail: String, open: () -> Unit, modifier: Modifier = Modifier) {
    Card(item.name, detail, PosterSize.width, open, modifier) { remote ->
        CardPicture(item.poster, PosterSize, Modifier.indication(remote, FocusRing(Corner)))
    }
}

/** What has a wide picture: an episode, a chapter or an extra. [over] is on its picture and [under] below its texts */
@Composable
fun WideCard(
    picture: Image?,
    width: Dp,
    title: String,
    detail: String,
    press: () -> Unit,
    modifier: Modifier = Modifier,
    look: Modifier = Modifier,
    under: @Composable () -> Unit = {},
    over: @Composable BoxScope.() -> Unit = {},
) {
    Card(title, detail, width, press, modifier, under) { remote ->
        Box(Modifier.indication(remote, FocusRing(Corner)).then(look)) {
            CardPicture(picture, DpSize(width, width * 9 / 16))
            over()
        }
    }
}

/** The whole card has the focus, and its parts show it */
@Composable
private fun Card(
    title: String,
    detail: String,
    width: Dp,
    press: () -> Unit,
    modifier: Modifier,
    under: @Composable () -> Unit = {},
    picture: @Composable (InteractionSource) -> Unit,
) {
    val remote = remember { MutableInteractionSource() }

    Column(modifier.width(width).clickable(remote, indication = null, role = Role.Button, onClick = press)) {
        picture(remote)
        Column(Modifier.padding(top = 7.dp).indication(remote, FocusDrop()), Arrangement.spacedBy(1.dp)) {
            Label(title, TextStyles.CardName, Colors.Text, lines = 1)
            Label(detail, TextStyles.CardLine, Colors.Detail, lines = 1)
            under()
        }
    }
}

/** Dark until its picture is there, or when there is none */
@Composable
private fun CardPicture(image: Image?, size: DpSize, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(RoundedCornerShape(Corner)).background(Colors.Shape)) {
        if (image != null) Picture(image, size, Modifier.fillMaxSize())
    }
}
