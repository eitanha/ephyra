package ephyra.tv.details

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import ephyra.tv.components.Shapes

private val Lines = listOf(
    DpRect(48.dp, 170.dp, 268.dp, 182.dp),
    DpRect(48.dp, 194.dp, 468.dp, 205.dp),
    DpRect(48.dp, 212.dp, 448.dp, 223.dp),
    DpRect(48.dp, 230.dp, 398.dp, 241.dp),
    DpRect(48.dp, 259.dp, 153.dp, 295.dp),
    DpRect(163.dp, 259.dp, 199.dp, 295.dp),
    DpRect(209.dp, 259.dp, 245.dp, 295.dp),
    DpRect(48.dp, 386.dp, 153.dp, 400.dp),
)
private val Pictures = listOf(DpRect(48.dp, 68.dp, 280.dp, 158.dp)) +
    List(8) { DpRect((48 + 122 * it).dp, 410.dp, (158 + 122 * it).dp, 575.dp) }

/** Details while it loads. It looks like a movie's page, since it does not know yet what it will show */
@Composable
fun DetailsShapes() = Shapes(Lines, Pictures)
