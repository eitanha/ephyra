package ephyra.tv.later

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import ephyra.tv.ui.startFocus

/** In the place of the pages that the prototype gets in its next steps. It goes away with the last of them */
@Composable
fun LaterScreen(back: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Colors.Ground),
        Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Label(stringResource(R.string.later), TextStyles.Body, Colors.Label)
        GlassButton(stringResource(R.string.back), back, modifier = Modifier.startFocus())
    }
}
