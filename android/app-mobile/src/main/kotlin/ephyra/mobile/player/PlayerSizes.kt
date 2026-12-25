package ephyra.mobile.player

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.windowSize

/** The side of a button, and of the icon in it */
class IconSize(val button: Dp, val icon: Dp)

/**
 * The sizes of the player that a phone on its side and a tablet do not share. [high] is how far up the controls reach with their bar, and
 * [over] is the height of what lies over the end of the film
 */
class PlayerSizes(
    val edge: Dp,
    val top: Dp,
    val bottom: Dp,
    val back: IconSize,
    val corner: IconSize,
    val play: IconSize,
    val skip: IconSize,
    val episode: IconSize,
    val betweenButtons: Dp,
    val pill: Dp,
    val high: Dp,
    val over: Dp,
    val preview: DpSize,
    val card: Dp,
    val title: TextStyle,
    val detail: TextStyle,
)

private val Phone = PlayerSizes(
    edge = 48.dp,
    top = 16.dp,
    bottom = 16.dp,
    back = IconSize(44.dp, 26.dp),
    corner = IconSize(44.dp, 24.dp),
    play = IconSize(64.dp, 40.dp),
    skip = IconSize(56.dp, 34.dp),
    episode = IconSize(48.dp, 26.dp),
    betweenButtons = 40.dp,
    pill = 44.dp,
    high = 100.dp,
    over = 112.dp,
    preview = DpSize(192.dp, 108.dp),
    card = 200.dp,
    TextStyles.PlayerTitle,
    TextStyles.PlayerDetail,
)

private val Tablet = PlayerSizes(
    edge = 40.dp,
    top = 24.dp,
    bottom = 28.dp,
    back = IconSize(56.dp, 30.dp),
    corner = IconSize(52.dp, 26.dp),
    play = IconSize(88.dp, 56.dp),
    skip = IconSize(76.dp, 46.dp),
    episode = IconSize(64.dp, 34.dp),
    betweenButtons = 56.dp,
    pill = 48.dp,
    high = 124.dp,
    over = 128.dp,
    preview = DpSize(288.dp, 162.dp),
    card = 256.dp,
    TextStyles.LargePlayerTitle,
    TextStyles.LargePlayerDetail,
)

/** Whether there is room for the design's tablet layout. A phone on its side is wide, but too low for it. It does not matter how it is held */
@Composable
fun isBig() = windowSize().let { minOf(it.width, it.height) } >= 600.dp

@Composable
fun playerSizes() = if (isBig()) Tablet else Phone

/** Away from the sides of the screen, and from a camera there */
@Composable
fun playerEdges(): PaddingValues {
    val edge = playerSizes().edge
    return WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal).add(WindowInsets(left = edge, right = edge)).asPaddingValues()
}
