package ephyra.tv.details

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import ephyra.shared.ui.components.drawSoftLight
import ephyra.tv.components.Shapes

private val Texts = listOf(
    DpRect(48.dp, 179.dp, 408.dp, 319.dp), // The logo
    DpRect(48.dp, 335.dp, 268.dp, 347.dp),
    DpRect(48.dp, 359.dp, 468.dp, 370.dp),
    DpRect(48.dp, 377.dp, 448.dp, 388.dp),
    DpRect(48.dp, 395.dp, 398.dp, 406.dp),
    DpRect(48.dp, 492.dp, 153.dp, 506.dp),
)
private val Buttons = listOf(
    DpRect(48.dp, 424.dp, 153.dp, 460.dp),
    DpRect(163.dp, 424.dp, 199.dp, 460.dp),
    DpRect(209.dp, 424.dp, 245.dp, 460.dp),
)
private val Cards = List(8) { DpRect((48 + 122 * it).dp, 518.dp, (158 + 122 * it).dp, 683.dp) }

/** Details while it loads. It looks like a movie's page, since it does not know yet what it will show */
@Composable
fun DetailsShapes() {
    Spacer(Modifier.fillMaxSize().drawBehind { drawSoftLight(Offset(size.width * .74f, size.height * .2f), size.width * .42f, size.height * .56f) })
    Shapes(Texts, Cards, Buttons)
}
