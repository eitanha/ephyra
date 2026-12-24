package ephyra.tv.player

import androidx.annotation.StringRes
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
import ephyra.core.Kind
import ephyra.shared.R as Shared
import ephyra.shared.core.text
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.tv.R
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

/** In the place of a film that cannot play, or that stopped. [item] is null when not even that is known */
@Composable
fun PlayerProblem(item: Item?, error: CoreException, tryAgain: () -> Unit, leave: () -> Unit, signIn: () -> Unit) {
    val signedOut = error is CoreException.Unauthorized

    Column(
        Modifier.fillMaxSize().background(Colors.Ground),
        Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Icon(R.drawable.ic_problem, Colors.Detail, Modifier.size(32.dp))
        Label(stringResource(title(item?.kind)), TextStyles.ProblemTitle, Colors.Text, modifier = Modifier.semantics { heading() })
        Label(stringResource(error.text()), TextStyles.ProblemText, Colors.Secondary, modifier = Modifier.widthIn(max = 450.dp))
        Row(Modifier.padding(top = 7.dp), Arrangement.spacedBy(13.dp)) {
            PrimaryButton(
                stringResource(if (signedOut) Shared.string.sign_in_sign_in else Shared.string.try_again),
                if (signedOut) signIn else tryAgain,
                modifier = Modifier.startFocus(),
            )
            GlassButton(stringResource(Shared.string.back), leave)
        }
    }
}

@StringRes
private fun title(kind: Kind?) = when (kind) {
    Kind.MOVIE -> Shared.string.player_problem_movie
    Kind.EPISODE -> Shared.string.player_problem_episode
    else -> Shared.string.player_problem
}
