package ephyra.mobile.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.mobile.components.ButtonShape
import ephyra.mobile.components.RowShapes
import ephyra.mobile.components.Shape
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sizes
import ephyra.shared.look.softLight

/** Details while it loads. Like the page, a tablet has the text over the buttons, and a phone under them */
@Composable
fun DetailsShapes() {
    val wide = isWide()
    val logo = LogoSize.of(wide)

    Column(
        Modifier.fillMaxSize().drawBehind {
            if (wide) softLight(Offset(size.width * .74f, size.height * .16f), size.width * .45f, size.height * .54f)
            else softLight(Offset(size.width / 2, size.height * .14f), size.width, size.height * .62f)
        },
        Arrangement.spacedBy(sizes().section),
    ) {
        TopFrame(item = null) {
            Shape(logo.width, logo.height)
            Shape(280.dp, 13.dp)
            if (wide) {
                TextShapes(listOf(540.dp, 520.dp, 420.dp))
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
                    ButtonShape(140.dp, 52.dp)
                    repeat(2) { ButtonShape(52.dp, 52.dp) }
                }
            } else {
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
                    ButtonShape(0.dp, 48.dp, Modifier.weight(1f))
                    repeat(2) { ButtonShape(48.dp, 48.dp) }
                }
                TextShapes(listOf(350.dp, 340.dp, 350.dp, 220.dp))
            }
            Spacer(Modifier.height(sizes().chip)) // Where the choice of sound and subtitles will be
        }
        RowShapes(sizes().poster, sizes().poster * 1.5f)
    }
}

@Composable
private fun TextShapes(lines: List<Dp>) =
    Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) { for (line in lines) Shape(line, 13.dp) }
