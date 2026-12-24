package ephyra.tv.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import ephyra.tv.components.CardLook
import ephyra.tv.components.drawCard
import ephyra.tv.ui.Colors

private val HEADING = 33.dp

/** A poster and its texts */
private val LINE = 198.dp

/** What a [PosterLine] shows now. Setting the same again draws nothing */
class ShownLine {
    var line by mutableStateOf<GridLine?>(null, referentialEqualityPolicy())
        private set

    /** Null until they are being made */
    var parts by mutableStateOf<LineParts?>(null, referentialEqualityPolicy())
        private set
    private val looks = List(COLUMNS) { mutableFloatStateOf(0f) }

    /** [look] says how much a poster of the list shows that the remote is on it, from 0 to 1 */
    fun show(line: GridLine?, parts: LineParts?, look: (Int) -> Float) {
        this.line = line
        this.parts = parts
        looks.forEachIndexed { column, shown -> shown.floatValue = if (line == null) 0f else look(line.first + column) }
    }

    fun look(column: Int) = looks[column].floatValue
}

/**
 * A line of posters, with its heading. Showing another line composes nothing. Each poster is a layer of its own and only draws
 * again when something changes on it: drawing a whole line takes a TV most of the time it has for a frame.
 */
@Composable
fun PosterLine(shown: ShownLine, modifier: Modifier = Modifier) {
    Box(modifier.padding(horizontal = 48.dp)) {
        Spacer(Modifier.graphicsLayer().fillMaxWidth().height(HEADING).drawBehind { shown.parts?.heading?.let { drawText(it, Colors.Text) } })
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            repeat(COLUMNS) { column -> Poster(shown, column) }
        }
    }
}

@Composable
private fun Poster(shown: ShownLine, column: Int) = Spacer(
    Modifier
        .graphicsLayer { translationY = if (shown.line?.heading == null) 0f else HEADING.toPx() }
        .size(CardLook.Poster.width, LINE) // With the texts: Android does not draw a shortened text that is outside its layer
        .drawBehind {
            if (column in shown.line?.items.orEmpty().indices) drawCard(shown.parts?.posters?.getOrNull(column), CardLook.Poster, shown.look(column))
        },
)
