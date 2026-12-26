package ephyra.mobile.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.CoreException
import ephyra.core.Item
import ephyra.mobile.components.ButtonSize
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.PrimaryButton
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.features.player.unplayableText
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors

/** In the place of a film that cannot play, or that stopped. [item] is null when not even that is known */
@Composable
fun PlayerProblem(item: Item?, error: CoreException, tryAgain: () -> Unit, leave: () -> Unit, signIn: () -> Unit) {
    val signedOut = error is CoreException.Unauthorized

    Column(
        Modifier.fillMaxSize().background(Colors.Ground).padding(playerEdges()),
        Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(Shared.drawable.ic_problem, Colors.Detail, Modifier.size(32.dp))
        Label(stringResource(unplayableText(item?.kind)), TextStyles.MessageTitle, Colors.Text, modifier = Modifier.semantics { heading() })
        Label(stringResource(error.text()), TextStyles.Message, Colors.Secondary, modifier = Modifier.widthIn(max = 480.dp))
        Row(Modifier.padding(top = 5.dp), Arrangement.spacedBy(12.dp)) {
            PrimaryButton(
                stringResource(if (signedOut) Shared.string.sign_in_sign_in else Shared.string.try_again),
                if (signedOut) signIn else tryAgain,
                size = ButtonSize.Medium,
            )
            GlassButton(stringResource(Shared.string.back), leave, size = ButtonSize.Medium)
        }
    }
}
