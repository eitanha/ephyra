package ephyra.mobile.home

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Image
import ephyra.core.Item
import ephyra.mobile.components.Backdrop
import ephyra.mobile.components.ButtonShape
import ephyra.mobile.components.ButtonSize
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.IconButton
import ephyra.mobile.components.PrimaryButton
import ephyra.mobile.components.Shape
import ephyra.mobile.components.backdrop
import ephyra.mobile.components.glass
import ephyra.mobile.ui.Cropped
import ephyra.mobile.ui.Shade
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.press
import ephyra.mobile.ui.ripple
import ephyra.mobile.ui.windowSize
import ephyra.shared.R as Shared
import ephyra.shared.features.home.Featured
import ephyra.shared.images.logoRequest
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.LabeledTitleLogo
import ephyra.shared.ui.components.ShimmerState
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.theme.Colors

private val LogoSize = DpSize(270.dp, 104.dp)
private val LargeLogoSize = DpSize(320.dp, 124.dp)
private val Space = 10.dp
private val LargeSpace = 14.dp

/**
 * What Home opens with: the text at the bottom of a high picture, or at the left of a wide one. A tap opens the page of the title, except
 * on the button that plays
 */
@Composable
fun Featured(featured: Featured, play: (Item) -> Unit, open: (Item) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val texts = remember(resources) { ItemFormatter(resources) }
    val about = featured.title
    val facts = texts.facts(about)
    val playText = texts.playButton(featured.playItem)
    val touch = remember { MutableInteractionSource() }

    // A keyboard only gets the buttons, since its arrows would not lead from the frame to what is in it
    Frame(about.backdrop, modifier.focusProperties { canFocus = false }.press({ open(about) }, touch), touch) {
        if (isWide()) {
            Column(Modifier.align(Alignment.BottomStart).padding(32.dp).width(460.dp), Arrangement.spacedBy(LargeSpace)) {
                FeaturedName(about, LargeLogoSize, TextStyles.LargeItemTitle, LargeSpace)
                if (facts.isNotEmpty()) Label(facts, TextStyles.LargeFacts, Colors.Label, maxLines = 1)
                about.overview?.let { Label(it, TextStyles.Overview, Colors.Description, maxLines = 3) }
                WideButtons(playText, { play(featured.playItem) }, { open(about) })
            }
        } else {
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp), Arrangement.spacedBy(Space)) {
                FeaturedName(about, LogoSize, TextStyles.ItemTitle, Space)
                if (facts.isNotEmpty()) Label(facts, TextStyles.Facts, Colors.Label, maxLines = 1)
                PhoneButtons(playText, { play(featured.playItem) }, { open(about) })
            }
        }
    }
}

@Composable
private fun FeaturedName(about: Item, logo: DpSize, style: TextStyle, space: Dp) {
    LabeledTitleLogo(about.name, about.logo, logo, style, space) {
        Label(stringResource(Shared.string.home_featured).uppercase(), TextStyles.Eyebrow, Colors.Eyebrow, maxLines = 1)
    }
}

@Composable
private fun WideButtons(playText: String, play: () -> Unit, open: () -> Unit) {
    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
        PrimaryButton(playText, play, Shared.drawable.ic_play)
        GlassButton(stringResource(Shared.string.home_more_info), open, Shared.drawable.ic_info)
    }
}

@Composable
private fun PhoneButtons(playText: String, play: () -> Unit, open: () -> Unit) {
    Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(10.dp)) {
        PrimaryButton(playText, play, Shared.drawable.ic_play, ButtonSize.Medium, Modifier.weight(1f).heightIn(min = 48.dp))
        IconButton(Shared.drawable.ic_info, stringResource(Shared.string.home_more_info), open, Modifier.glass(), side = 48.dp, iconSide = 20.dp)
    }
}

private val Phone = Cropped("featured on a phone", Shade(across = false, .3f to 0f, .57f to .8f, .8f to .88f, 1f to .95f))

/** It keeps more of the picture's upper part, where the faces are */
private val Wide = Cropped("featured on a tablet", Shade(across = true, 0f to .94f, .34f to .7f, .66f to 0f), show = .3f)

/**
 * The [picture] is asked for at the least height, also when the text makes the frame higher, and then covers all of it. The ripple of [touch]
 * is on it, below the text
 */
@Composable
private fun Frame(
    picture: Image?,
    modifier: Modifier,
    touch: InteractionSource = remember { MutableInteractionSource() },
    text: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (isWide()) 20.dp else 16.dp)
    val height = featuredHeight(windowSize())

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .background(Colors.FeaturedShape, shape),
    ) {
        if (picture != null) {
            Backdrop(picture, DpSize(maxWidth, height), if (isWide()) Wide else Phone, Modifier.matchParentSize().clip(shape))
        }
        Box(Modifier.matchParentSize().border(1.dp, Colors.FeaturedLine, shape).ripple(touch, shape))
        text()
    }
}

/**
 * Most of the screen, so that the first row looks in below it. On a phone on its side it is higher than that, for the text. Large text can
 * make it higher still
 */
fun featuredHeight(window: DpSize) = (window.height * .71f).coerceIn(420.dp, 600.dp)

/** What it shows of the server's pictures when it is [width] wide, to load ahead */
fun Context.featuredPictures(about: Item, width: Dp, window: DpSize, density: Density) = listOfNotNull(
    about.backdrop?.let { backdrop(it, DpSize(width, featuredHeight(window)), if (window.isWide) Wide else Phone, density) },
    about.logo?.let { logoRequest(it, if (window.isWide) LargeLogoSize else LogoSize, density) },
)

/** While Home loads */
@Composable
fun FeaturedShape(shimmer: ShimmerState, modifier: Modifier = Modifier) {
    val color = Colors.LoadingOnFeatured

    Frame(picture = null, modifier) {
        if (isWide()) {
            Column(Modifier.align(Alignment.BottomStart).padding(32.dp), Arrangement.spacedBy(14.dp)) {
                Shape(shimmer, Modifier.size(84.dp, 12.dp), color)
                Shape(shimmer, Modifier.size(LargeLogoSize), color)
                Shape(shimmer, Modifier.size(270.dp, 14.dp), color)
                Shape(shimmer, Modifier.size(450.dp, 14.dp), color)
                Shape(shimmer, Modifier.size(400.dp, 14.dp), color)
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
                    ButtonShape(shimmer, Modifier.size(188.dp, 52.dp), color)
                    ButtonShape(shimmer, Modifier.size(138.dp, 52.dp), color)
                }
            }
        } else {
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp), Arrangement.spacedBy(12.dp)) {
                Shape(shimmer, Modifier.size(76.dp, 12.dp), color, corner = 4.dp)
                Shape(shimmer, Modifier.size(LogoSize), color, corner = 10.dp)
                Shape(shimmer, Modifier.size(250.dp, 13.dp), color)
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(10.dp)) {
                    ButtonShape(shimmer, Modifier.weight(1f).height(48.dp), color)
                    ButtonShape(shimmer, Modifier.size(48.dp, 48.dp), color)
                }
            }
        }
    }
}
