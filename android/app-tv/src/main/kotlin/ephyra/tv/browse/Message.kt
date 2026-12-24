package ephyra.tv.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.tv.R
import ephyra.tv.components.GlassButton
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles

/** In place of the posters, when there are none */
@Composable
fun Message(content: @Composable () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }

/** As on Home, when there is nothing at all */
@Composable
fun Nothing(text: String, tryAgain: () -> Unit, modifier: Modifier = Modifier) = Message {
    Label(text, TextStyles.Body, Colors.Label)
    GlassButton(stringResource(R.string.try_again), tryAgain, modifier = modifier)
}
