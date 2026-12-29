package ephyra.mobile.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.core.CoreException
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.shared.R as Shared
import ephyra.shared.features.UiState
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.text
import ephyra.shared.ui.theme.Colors

/**
 * What every page shows: its content, a problem, or grey shapes while it loads. [signIn] is for pages of a user. A problem that comes
 * while the content is there shows over it, [notice] from the edges of the screen. [around] is what the page has around the shapes
 * and a problem too.
 */
@Composable
fun <T : Any> Page(
    state: UiState<T>,
    tryAgain: () -> Unit,
    signIn: () -> Unit = tryAgain,
    notice: PaddingValues = PaddingValues(top = 60.dp),
    around: @Composable (@Composable () -> Unit) -> Unit = { it() },
    loading: @Composable () -> Unit = {},
    content: @Composable BoxScope.(T) -> Unit,
) {
    val (value, error) = state

    Box(Modifier.fillMaxSize().background(Colors.Ground), Alignment.Center) {
        when {
            value != null -> content(value)
            error != null -> around { Problem(error, tryAgain, signIn) }
            else -> around(loading)
        }

        if (value != null && error != null) {
            Notice(error, tryAgain, signIn, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(notice).padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun Problem(error: CoreException, tryAgain: () -> Unit, signIn: () -> Unit) {
    val (text, press) = wayOut(error, tryAgain, signIn)

    Column(Modifier.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
        Label(stringResource(error.text()), TextStyles.Message, Colors.Label, modifier = Modifier.widthIn(max = 320.dp))
        GlassButton(text, press, size = ButtonSize.Medium)
    }
}

/** A problem and the way out of it, in one line */
@Composable
private fun Notice(error: CoreException, tryAgain: () -> Unit, signIn: () -> Unit, modifier: Modifier = Modifier) {
    val (text, press) = wayOut(error, tryAgain, signIn)

    Row(
        modifier
            .pointerInput(Unit) {} // A finger beside its button must not reach the page below it
            .heightIn(min = 48.dp)
            .background(Colors.Surface, CircleShape)
            .padding(start = 18.dp, end = 6.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        Label(stringResource(error.text()), TextStyles.Notice, Colors.OnGlass, modifier = Modifier.weight(1f, fill = false))
        Label(text, TextStyles.SmallButton, Colors.Text, maxLines = 1, Modifier.press(press).padding(12.dp, 9.dp))
    }
}

/** Only signing in helps a user whose sign-in ended */
@Composable
private fun wayOut(error: CoreException, tryAgain: () -> Unit, signIn: () -> Unit) = when (error) {
    is CoreException.Unauthorized -> stringResource(Shared.string.sign_in_sign_in) to signIn
    else -> stringResource(Shared.string.try_again) to tryAgain
}
