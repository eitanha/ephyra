package ephyra.mobile.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

/** In place of the posters, when there are none. [button] is a way on */
@Composable
fun Message(title: String, hint: String, modifier: Modifier = Modifier, button: @Composable () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(12.dp),
        Alignment.CenterHorizontally,
    ) {
        Label(title, TextStyles.MessageTitle, Colors.Text)
        Label(hint, TextStyles.Message, Colors.Secondary, modifier = Modifier.widthIn(max = 310.dp).padding(bottom = 12.dp))
        button()
    }
}

/** When there is nothing at all on the server */
@Composable
fun Nothing(text: String, tryAgain: () -> Unit) {
    Column(Modifier.padding(horizontal = 32.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
        Label(text, TextStyles.Message, Colors.Label)
        GlassButton(stringResource(Shared.string.try_again), tryAgain, size = ButtonSize.Medium)
    }
}
