package ephyra.mobile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Image
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.press
import ephyra.mobile.ui.ripple
import ephyra.mobile.ui.sizes
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.look.Picture
import ephyra.shared.look.ProgressLine

private val Corner = RoundedCornerShape(8.dp)

/** A movie or a series, with its poster. [onPicture] is what lies on that */
@Composable
fun PosterCard(
    poster: Image?,
    title: String,
    detail: String?,
    open: () -> Unit,
    width: Dp = sizes().poster,
    onPicture: @Composable BoxScope.() -> Unit = {},
) = Card(poster, DpSize(width, width * 1.5f), title, sizes().posterTitle, detail, open, onPicture = onPicture)

/** Something to play, with a picture of it. [watched] is how much of it was, from 0 to 1, and [about] is more text under it */
@Composable
fun WideCard(
    picture: Image?,
    title: String,
    detail: String?,
    open: () -> Unit,
    width: Dp = sizes().wideCard,
    watched: Float = 0f,
    about: String? = null,
    modifier: Modifier = Modifier,
    onPicture: @Composable BoxScope.() -> Unit = {},
) = Card(picture, DpSize(width, width * 9 / 16), title, sizes().cardTitle, detail, open, about, modifier) {
    if (watched > 0f) Watched(watched)
    onPicture()
}

/** The end of the picture is darker, so that the line is seen on any */
@Composable
private fun BoxScope.Watched(part: Float) {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp).background(UnderLine))
    ProgressLine(part, Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth().height(4.dp))
}

private val UnderLine = Brush.verticalGradient(listOf(Colors.Ground.copy(alpha = 0f), Colors.Ground.copy(alpha = .6f)))

@Composable
private fun Card(
    picture: Image?,
    size: DpSize,
    title: String,
    titleStyle: TextStyle,
    detail: String?,
    open: () -> Unit,
    about: String? = null,
    modifier: Modifier = Modifier,
    onPicture: @Composable BoxScope.() -> Unit,
) {
    val touch = remember { MutableInteractionSource() }

    Column(modifier.width(size.width).press(open, touch), Arrangement.spacedBy(sizes().underPicture)) {
        Box(Modifier.size(size).ripple(touch, Corner).background(Colors.Shape)) {
            if (picture != null) Picture(picture, size, Modifier.fillMaxSize())
            onPicture()
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Label(title, titleStyle, Colors.Text, lines = 1)
            if (!detail.isNullOrEmpty()) Label(detail, sizes().cardDetail, Colors.Detail, lines = 1)
        }
        if (about != null) About(about)
    }
}

/** As high as all of its lines, so that the row does not get higher when a card with more text comes in */
@Composable
private fun About(text: String) =
    Label(text, TextStyles.CardAbout, Colors.Secondary, lines = 2, Modifier.heightIn(min = heightOf(TextStyles.CardAbout, TextStyles.CardAbout)))
