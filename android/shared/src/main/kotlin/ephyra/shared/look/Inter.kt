package ephyra.shared.look

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import ephyra.shared.R

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** What the design turns on in Inter: its own forms of some letters, and for a [time] digits that are all as wide, so that nothing moves */
private const val LETTERS = "'cv11', 'ss01'"
private const val TIME = "$LETTERS, 'tnum'"

/** A text style in the design's font. Each app has its own, named by their role */
fun inter(size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal, time: Boolean = false) = TextStyle(
    fontSize = size,
    lineHeight = line,
    fontWeight = weight,
    fontFamily = Inter,
    fontFeatureSettings = if (time) TIME else LETTERS,
)
