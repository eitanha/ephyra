package ephyra.tv.components

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.DpSize
import ephyra.core.Image
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.Picture

/** The logo of a movie or series, or its [name] when there is none or it cannot be loaded */
@Composable
fun Name(name: String, logo: Image?, size: DpSize, style: TextStyle, modifier: Modifier = Modifier, color: Color = Colors.Text) {
    var failed by remember(logo) { mutableStateOf(false) }

    if (logo == null || failed) {
        return Label(name, style, color, lines = 2, modifier = modifier.semantics { heading() })
    }
    val described = Modifier.size(size).semantics {
        contentDescription = name
        heading()
    }
    Picture(logo, size, described, ContentScale.Fit, Alignment.BottomStart, failed = { failed = true })
}
