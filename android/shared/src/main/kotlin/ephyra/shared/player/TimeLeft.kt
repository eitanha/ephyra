package ephyra.shared.player

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.texts.clock

/** The time that is left after [atMs]. It always has the width of the longest one, or the bar beside it would move under the finger */
@Composable
fun TimeLeft(lengthMs: Long, atMs: Long, style: TextStyle) {
    val longest = rememberTextMeasurer().measure(clock(lengthMs), style, maxLines = 1).size.width
    val width = with(LocalDensity.current) { longest.toDp() }

    Label(
        clock((lengthMs - atMs).coerceAtLeast(0)),
        style.copy(textAlign = TextAlign.End),
        Colors.Text,
        lines = 1,
        modifier = Modifier.width(width),
    )
}
