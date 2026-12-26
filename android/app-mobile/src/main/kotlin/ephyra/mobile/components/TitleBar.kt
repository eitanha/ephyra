package ephyra.mobile.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.TextStyles
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

/** How high a [TitleBar] is */
val TITLE_BAR = 60.dp

/** On a phone, in place of the [Bar] on a page that the bar does not lead to */
@Composable
fun TitleBar(title: String, back: () -> Unit) {
    Row(Modifier.fillMaxSize(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        BackButton(back)
        Label(title, TextStyles.SectionTitle, Colors.Text, maxLines = 1, Modifier.semantics { heading() })
    }
}
