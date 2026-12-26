package ephyra.shared.ui.theme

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

/** What the design turns on in Inter: its own forms of some letters, and for a time digits that are all as wide, so that nothing moves */
private const val LETTER_FORMS = "'cv11', 'ss01'"
private const val TABULAR_DIGITS = "$LETTER_FORMS, 'tnum'"

/** A text style in the design's font. Each app has its own, named by their role */
fun inter(size: TextUnit, lineHeight: TextUnit, weight: FontWeight = FontWeight.Normal, hasTabularDigits: Boolean = false) = TextStyle(
    fontSize = size,
    lineHeight = lineHeight,
    fontWeight = weight,
    fontFamily = Inter,
    fontFeatureSettings = if (hasTabularDigits) TABULAR_DIGITS else LETTER_FORMS,
)
