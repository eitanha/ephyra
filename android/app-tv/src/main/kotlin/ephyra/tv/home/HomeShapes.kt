package ephyra.tv.home

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.Shapes

/** Where the parts of Featured will be: the logo is between its texts */
private val FeaturedTexts = listOf(
    DpRect(76.dp, 190.dp, 136.dp, 199.dp),
    DpRect(76.dp, 210.dp, 308.dp, 300.dp),
    DpRect(76.dp, 311.dp, 286.dp, 323.dp),
    DpRect(76.dp, 334.dp, 386.dp, 345.dp),
    DpRect(76.dp, 352.dp, 386.dp, 363.dp),
)
private val FeaturedButtons = listOf(
    DpRect(76.dp, 380.dp, 211.dp, 416.dp),
    DpRect(221.dp, 380.dp, 326.dp, 416.dp),
)

/** And those of the first row, as far as it looks in */
private val RowName = listOf(DpRect(48.dp, 463.5.dp, 178.dp, 477.5.dp))
private val RowCards = List(9) { DpRect((48 + 108 * it).dp, 487.dp, (144 + 108 * it).dp, 631.dp) }

/** Home while it loads */
@Composable
fun HomeShapes() {
    Spacer(Modifier.fillMaxSize().drawBehind { featuredShape() })
    Shapes(FeaturedTexts, buttons = FeaturedButtons, color = Colors.LoadingOnFeatured)
    Shapes(RowName, RowCards)
}
