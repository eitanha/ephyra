package ephyra.tv.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.tv.ui.TextStyles

/** What a row of cards has */
@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) =
    Label(title, TextStyles.SectionTitle, Colors.Text, lines = 1, modifier = modifier.semantics { heading() })
