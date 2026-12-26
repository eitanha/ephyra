package ephyra.tv.home

import android.content.Context
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.size
import androidx.compose.ui.unit.width
import ephyra.core.Image
import ephyra.core.Item
import ephyra.shared.R as Shared
import ephyra.shared.features.home.Featured
import ephyra.shared.images.imageRequest
import ephyra.shared.images.logoRequest
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.LabeledTitleLogo
import ephyra.shared.ui.components.RemoteImage
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.Cropped
import ephyra.tv.ui.Shade
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.leaves
import ephyra.tv.ui.rememberParts

private val LogoSize = DpSize(232.dp, 90.dp)
private val Space = 10.dp

/** Where the picture is */
private val Card = DpRect(DpOffset(48.dp, 64.dp), DpSize(864.dp, 380.dp))
private val Corner = 14.dp

/** Dark at the left, for the text. It keeps more of the picture's upper part, where the faces are */
private val ForText = Cropped(
    "featured",
    Shade(across = true, 0f to .94f, .34f to .74f, .64f to 0f),
    corner = Corner / Card.width,
    show = .25f,
)

/** The picture of what Home opens with. [gone] is how far it has scrolled away, from 0 to 1. [done] also when it could not be loaded */
@Composable
fun FeaturedPicture(image: Image?, gone: () -> Float, done: () -> Unit = {}) {
    var loaded by remember(image) { mutableStateOf(false) }

    Box(
        Modifier.padding(start = Card.left, top = Card.top).size(Card.size).leaves(gone, up = FirstScreenStep).drawWithContent {
            if (!loaded) drawRoundRect(Colors.Surface, cornerRadius = CornerRadius(Corner.toPx()))
            drawContent()
            featuredLine()
        },
    ) {
        if (image != null) RemoteImage(image, Card.size, Modifier.fillMaxSize(), transformation = ForText, onLoaded = { loaded = true; done() }, onFailed = done)
    }
}

/** What it shows of the server's pictures, to load ahead */
fun Context.featuredPictures(about: Item, density: Density) = listOfNotNull(
    about.backdrop?.let { imageRequest(it, Card.size, density, transformation = ForText) },
    about.logo?.let { logoRequest(it, LogoSize, density) },
)

/** Along the inside of the picture's edge */
private fun DrawScope.featuredLine() = inset(.25.dp.toPx()) {
    drawRoundRect(Colors.FeaturedLine, cornerRadius = CornerRadius(Corner.toPx() - .25.dp.toPx()), style = Stroke(.5.dp.toPx()))
}

/** The place of the picture while Home loads */
fun DrawScope.featuredShape() = translate(Card.left.toPx(), Card.top.toPx()) {
    inset(0f, 0f, size.width - Card.width.toPx(), size.height - Card.height.toPx()) {
        drawRoundRect(Colors.FeaturedShape, cornerRadius = CornerRadius(Corner.toPx()))
        featuredLine()
    }
}

/** What Home opens with, on its picture. Its buttons are always at the same height, whatever is missing above them. [down] is what is below */
@Composable
fun Featured(
    featured: Featured,
    play: (Item) -> Unit,
    open: (Item) -> Unit,
    modifier: Modifier = Modifier,
    down: FocusRequester = FocusRequester.Default,
) {
    val about = featured.title
    val resources = LocalResources.current
    val items = remember(resources) { ItemFormatter(resources) }
    val facts = remember(about, items) { items.facts(about) }

    Column(
        modifier.focusGroup().padding(start = 76.dp, top = 64.dp).size(360.dp, 352.dp),
        Arrangement.spacedBy(Space, Alignment.Bottom),
    ) {
        LabeledTitleLogo(about.name, about.logo, LogoSize, TextStyles.FeaturedTitle, Space) {
            Label(stringResource(Shared.string.home_featured).uppercase(), TextStyles.Eyebrow, Colors.Eyebrow, maxLines = 1)
        }
        if (facts.isNotEmpty()) Label(facts, TextStyles.Facts, Colors.Label, maxLines = 1)
        about.overview?.let { Label(it, TextStyles.Description, Colors.Description, maxLines = 2, modifier = Modifier.width(320.dp)) }

        Buttons(items.playButton(featured.playItem), { play(featured.playItem) }, { open(about) }, down)
    }
}

/** Coming up from the rows, the one used last has the focus */
@Composable
private fun Buttons(playText: String, play: () -> Unit, open: () -> Unit, down: FocusRequester) {
    val parts = rememberParts()

    with(parts) {
        Row(Modifier.padding(top = 6.dp).parts(), Arrangement.spacedBy(10.dp)) {
            PrimaryButton(playText, play, Shared.drawable.ic_play, Modifier.part(0).focusProperties { this.down = down })
            GlassButton(stringResource(Shared.string.home_more_info), open, Shared.drawable.ic_info, modifier = Modifier.part(1).focusProperties { this.down = down })
        }
    }
}
