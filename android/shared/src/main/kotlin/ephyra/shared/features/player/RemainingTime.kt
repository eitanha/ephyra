package ephyra.shared.features.player

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.formatTimestamp
import ephyra.shared.ui.theme.Colors
import kotlin.time.Duration

/** The time that is left after [position]. It always has the width of the longest one, or the bar beside it would move under the finger */
@Composable
fun RemainingTime(duration: Duration, position: Duration, style: TextStyle) {
    val longest = rememberTextMeasurer().measure(formatTimestamp(duration), style, maxLines = 1).size.width
    val width = with(LocalDensity.current) { longest.toDp() }

    Label(
        formatTimestamp((duration - position).coerceAtLeast(Duration.ZERO)),
        style.copy(textAlign = TextAlign.End),
        Colors.Text,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}
