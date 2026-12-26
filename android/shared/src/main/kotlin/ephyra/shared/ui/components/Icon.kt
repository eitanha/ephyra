package ephyra.shared.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource

/** One of the design's icons, at its own size. Decoration only: the text beside it says what it means */
@Composable
fun Icon(@DrawableRes icon: Int, color: Color, modifier: Modifier = Modifier) {
    Image(painterResource(icon), contentDescription = null, modifier, colorFilter = ColorFilter.tint(color))
}
