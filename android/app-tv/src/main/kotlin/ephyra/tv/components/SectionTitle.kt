package ephyra.tv.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.ui.TextStyles

/** What a row of cards has */
@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) =
    Label(title, TextStyles.SectionTitle, Colors.Text, maxLines = 1, modifier = modifier.semantics { heading() })
