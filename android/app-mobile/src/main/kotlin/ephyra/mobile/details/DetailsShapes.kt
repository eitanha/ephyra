package ephyra.mobile.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import ephyra.shared.ui.components.ShimmerState
import ephyra.shared.ui.components.drawSoftLight
import ephyra.shared.ui.components.rememberShimmerState

/** Details while it loads. Like the page, a tablet has the text over the buttons, and a phone under them */
@Composable
fun DetailsShapes() {
    val wide = isWide()
    val shimmer = rememberShimmerState()

    Column(
        Modifier.fillMaxSize().drawBehind {
            if (wide) drawSoftLight(Offset(size.width * .74f, size.height * .16f), size.width * .45f, size.height * .54f)
            else drawSoftLight(Offset(size.width / 2, size.height * .14f), size.width, size.height * .62f)
        },
        Arrangement.spacedBy(sizes().section),
    ) {
        if (wide) TopFrame(item = null) {
            Shape(shimmer, Modifier.size(logoSize(wide)))
            Shape(shimmer, Modifier.size(280.dp, 13.dp))
            TextShapes(shimmer, listOf(540.dp, 520.dp, 420.dp))
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(12.dp)) {
                ButtonShape(shimmer, Modifier.size(140.dp, 52.dp))
                repeat(2) { ButtonShape(shimmer, Modifier.size(52.dp, 52.dp)) }
            }
            Spacer(Modifier.height(sizes().chip)) // Where the choice of sound and subtitles will be
        } else TopFrame(item = null, below = { TextShapes(shimmer, listOf(350.dp, 340.dp, 350.dp, 220.dp)) }) {
            Shape(shimmer, Modifier.size(logoSize(wide)))
            Shape(shimmer, Modifier.size(280.dp, 13.dp))
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
                ButtonShape(shimmer, Modifier.weight(1f).height(48.dp))
                repeat(2) { ButtonShape(shimmer, Modifier.size(48.dp, 48.dp)) }
            }
        }
        RowShapes(shimmer, sizes().poster)
    }
}

@Composable
private fun TextShapes(shimmer: ShimmerState, lines: List<Dp>) =
    Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) { for (line in lines) Shape(shimmer, Modifier.size(line, 13.dp)) }
