package ephyra.mobile.home

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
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
import ephyra.mobile.ui.windowSize
import ephyra.shared.R as Shared
import ephyra.shared.home.Featured
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.look.Name
import ephyra.shared.look.request
import ephyra.shared.texts.ItemTexts

private val LogoSize = DpSize(270.dp, 104.dp)
private val LargeLogoSize = DpSize(320.dp, 124.dp)

/** What Home opens with: the text at the bottom of a high picture, or at the left of a wide one */
@Composable
fun Featured(featured: Featured, play: (Item) -> Unit, open: (Item) -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val texts = remember(resources) { ItemTexts(resources) }
    val about = featured.about
    val facts = texts.facts(about)
    val playText = texts.play(featured.play)

    Frame(about.backdrop, modifier) {
        if (isWide()) {
            Column(Modifier.align(Alignment.BottomStart).padding(32.dp).width(460.dp), Arrangement.spacedBy(14.dp)) {
                Label(stringResource(Shared.string.home_featured).uppercase(), TextStyles.Eyebrow, Colors.Eyebrow, lines = 1)
                Name(about.name, about.logo, LargeLogoSize, TextStyles.LargeItemTitle)
                if (facts.isNotEmpty()) Label(facts, TextStyles.LargeFacts, Colors.Label, lines = 1)
                about.overview?.let { Label(it, TextStyles.Overview, Colors.Description, lines = 3) }
                WideButtons(playText, { play(featured.play) }, { open(about) })
            }
        } else {
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp), Arrangement.spacedBy(10.dp)) {
                Name(about.name, about.logo, LogoSize, TextStyles.ItemTitle)
                if (facts.isNotEmpty()) Label(facts, TextStyles.Facts, Colors.Label, lines = 1)
                PhoneButtons(playText, { play(featured.play) }, { open(about) })
            }
        }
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

private val Phone = Cropped("featured on a phone", Shade(across = false, .48f to 0f, .8f to .85f, 1f to .95f))

/** It keeps more of the picture's upper part, where the faces are */
private val Wide = Cropped("featured on a tablet", Shade(across = true, 0f to .94f, .34f to .7f, .66f to 0f), show = .3f)

@Composable
private fun Frame(picture: Image?, modifier: Modifier, text: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(if (isWide()) 20.dp else 16.dp)
    val density = LocalDensity.current
    val least = featuredHeight(windowSize())
    var height by remember(least) { mutableStateOf(least) }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .heightIn(min = least)
            .onSizeChanged { height = with(density) { it.height.toDp() } }
            .background(Colors.FeaturedShape, shape),
    ) {
        if (picture != null) {
            Backdrop(picture, DpSize(maxWidth, height), if (isWide()) Wide else Phone, Modifier.matchParentSize().clip(shape))
        }
        Box(Modifier.matchParentSize().border(1.dp, Colors.FeaturedLine, shape))
        text()
    }
}

/**
 * Most of the screen, so that the first row looks in below it. On a phone on its side it is higher than that, for the text. Large text can
 * make it higher still
 */
private fun featuredHeight(window: DpSize) = (window.height * .71f).coerceIn(420.dp, 600.dp)

/** What it shows of the server's pictures when it is [width] wide, to load ahead */
fun Context.featuredPictures(about: Item, width: Dp, window: DpSize, density: Density) = listOfNotNull(
    about.backdrop?.let { backdrop(it, DpSize(width, featuredHeight(window)), if (window.isWide) Wide else Phone, density) },
    about.logo?.let { request(it, if (window.isWide) LargeLogoSize else LogoSize, density, ContentScale.Fit) },
)

/** While Home loads */
@Composable
fun FeaturedShape(modifier: Modifier = Modifier) {
    val color = Colors.LoadingOnFeatured

    Frame(picture = null, modifier) {
        if (isWide()) {
            Column(Modifier.align(Alignment.BottomStart).padding(32.dp), Arrangement.spacedBy(14.dp)) {
                Shape(84.dp, 12.dp, color = color)
                Shape(LargeLogoSize.width, LargeLogoSize.height, color = color)
                Shape(270.dp, 14.dp, color = color)
                Shape(450.dp, 14.dp, color = color)
                Shape(400.dp, 14.dp, color = color)
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
                    ButtonShape(188.dp, 52.dp, color = color)
                    ButtonShape(138.dp, 52.dp, color = color)
                }
            }
        } else {
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp), Arrangement.spacedBy(12.dp)) {
                Shape(LogoSize.width, LogoSize.height, color = color, corner = 10.dp)
                Shape(250.dp, 13.dp, color = color)
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(10.dp)) {
                    ButtonShape(0.dp, 48.dp, Modifier.weight(1f), color)
                    ButtonShape(48.dp, 48.dp, color = color)
                }
            }
        }
    }
}
