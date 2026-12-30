package ephyra.mobile.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset

/** Takes the space beside the page too, which its list keeps free with [edges], and that above and below when they have some. For a row that scrolls there */
fun Modifier.beyondEdges(edges: PaddingValues) = layout { content, space ->
    val start = edges.calculateStartPadding(layoutDirection).roundToPx()
    val end = edges.calculateEndPadding(layoutDirection).roundToPx()
    val top = edges.calculateTopPadding().roundToPx()
    val bottom = edges.calculateBottomPadding().roundToPx()
    val placed = content.measure(space.offset(start + end, top + bottom))

    layout(space.constrainWidth(placed.width - start - end), space.constrainHeight(placed.height - top - bottom)) { placed.placeRelative(-start, -top) }
}
