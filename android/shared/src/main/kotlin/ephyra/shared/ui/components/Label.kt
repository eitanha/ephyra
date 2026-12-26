package ephyra.shared.ui.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/** A text in one of the design's styles and colors. What does not fit in its lines ends in "…" */
@Composable
fun Label(text: String, style: TextStyle, color: Color, maxLines: Int = Int.MAX_VALUE, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines, color = { color })
}
