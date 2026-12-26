package ephyra.shared.features.player

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.ui.format.formatTimestamp

/** The time that is left after [positionMs]. It always has the width of the longest one, or the bar beside it would move under the finger */
@Composable
fun RemainingTime(durationMs: Long, positionMs: Long, style: TextStyle) {
    val longest = rememberTextMeasurer().measure(formatTimestamp(durationMs), style, maxLines = 1).size.width
    val width = with(LocalDensity.current) { longest.toDp() }

    Label(
        formatTimestamp((durationMs - positionMs).coerceAtLeast(0)),
        style.copy(textAlign = TextAlign.End),
        Colors.Text,
        lines = 1,
        modifier = Modifier.width(width),
    )
}
