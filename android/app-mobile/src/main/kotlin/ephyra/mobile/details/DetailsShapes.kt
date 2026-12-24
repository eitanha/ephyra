package ephyra.mobile.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ephyra.mobile.components.RowShapes
import ephyra.mobile.components.Shape
import ephyra.mobile.ui.sizes

/** Details while it loads: a title, its buttons, some text and a row of cards */
@Composable
fun DetailsShapes() {
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(sizes().section)) {
        TopFrame(item = null) {
            Shape(280.dp, 110.dp, corner = 10.dp)
            Shape(250.dp, 13.dp)
            Row(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
                Shape(200.dp, 48.dp, corner = 24.dp)
                repeat(2) { Shape(48.dp, 48.dp, corner = 24.dp) }
            }
            repeat(3) { Shape(330.dp, 13.dp) }
            Shape(210.dp, 13.dp)
        }
        RowShapes(sizes().poster, sizes().poster * 1.5f)
    }
}
