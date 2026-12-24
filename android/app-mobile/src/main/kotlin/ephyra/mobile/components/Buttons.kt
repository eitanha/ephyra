package ephyra.mobile.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.PressLook
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label

/** How big a button is. [icon] is the side of its icon */
enum class ButtonSize(val height: Dp, val padding: Dp, val icon: Dp, val text: TextStyle) {
    Small(36.dp, 16.dp, 14.dp, TextStyles.SmallButton),
    Medium(44.dp, 20.dp, 16.dp, TextStyles.MediumButton),
    Large(52.dp, 24.dp, 18.dp, TextStyles.LargeButton),
}

/** What the page is for */
@Composable
fun PrimaryButton(
    text: String,
    press: () -> Unit,
    @DrawableRes icon: Int? = null,
    size: ButtonSize = ButtonSize.Large,
    modifier: Modifier = Modifier,
) = Pill(text, icon, size, Colors.OnPrimary, modifier.press(press, PressLook.Primary).background(Colors.Primary, CircleShape))

/** A second choice beside it */
@Composable
fun GlassButton(
    text: String,
    press: () -> Unit,
    @DrawableRes icon: Int? = null,
    size: ButtonSize = ButtonSize.Large,
    modifier: Modifier = Modifier,
) = Pill(text, icon, size, Colors.OnGlass, modifier.press(press, PressLook.Glass).glass())

@Composable
private fun Pill(text: String, @DrawableRes icon: Int?, size: ButtonSize, color: Color, modifier: Modifier) {
    Row(
        modifier.heightIn(min = size.height).padding(horizontal = size.padding),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, color, Modifier.size(size.icon))
        Label(text, size.text, color, lines = 1)
    }
}

/** An icon alone, which [says] what it does to those who cannot see it. Bigger than its icon, for the finger */
@Composable
fun IconButton(
    @DrawableRes icon: Int,
    says: String,
    press: () -> Unit,
    modifier: Modifier = Modifier,
    side: Dp = 44.dp,
    iconSide: Dp = 22.dp,
    color: Color = Colors.Text,
) {
    Box(modifier.size(side).press(press, PressLook.Glass).semantics { contentDescription = says }, Alignment.Center) {
        Icon(icon, color, Modifier.size(iconSide))
    }
}

/** Its arrow stands in line with the page */
@Composable
fun BackButton(back: () -> Unit, modifier: Modifier = Modifier) =
    IconButton(Shared.drawable.ic_back, stringResource(Shared.string.back), back, modifier.offset(x = (-11).dp))

/** The design's glass, without its blur. Purple for something that is [on] */
fun Modifier.glass(on: Boolean = false) =
    background(if (on) Colors.On else Colors.Glass, CircleShape).border(1.dp, if (on) Colors.OnLine else Colors.GlassLine, CircleShape)
