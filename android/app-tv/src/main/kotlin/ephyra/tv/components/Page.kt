package ephyra.tv.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ephyra.core.CoreException
import ephyra.shared.R as Shared
import ephyra.shared.core.UiState
import ephyra.shared.core.text
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.texts.line
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

private val UnderBar = PaddingValues(top = 62.dp, end = 48.dp)

/**
 * What every page shows: its content, a problem, or grey shapes while it loads. [signIn] is for pages of a user. [notice] is where
 * a problem shows that comes while the content is there. It is null for a page that has a place of its own for a [Notice].
 */
@Composable
fun <T : Any> Page(
    state: UiState<T>,
    tryAgain: () -> Unit,
    signIn: () -> Unit = tryAgain,
    notice: PaddingValues? = UnderBar,
    loading: @Composable () -> Unit = {},
    content: @Composable (T) -> Unit,
) {
    val (value, error) = state
    val page = remember { FocusRequester() }

    Box(Modifier.fillMaxSize().background(Colors.Ground), Alignment.Center) {
        when {
            value != null -> Box(Modifier.focusRequester(page).focusGroup()) { content(value) }
            error != null -> Problem(error, tryAgain, signIn)
            else -> loading()
        }

        if (value != null && error != null && notice != null) {
            Notice(error, page, tryAgain, signIn, Modifier.align(Alignment.TopEnd).padding(notice))
        }
    }
}

@Composable
private fun Problem(error: CoreException, tryAgain: () -> Unit, signIn: () -> Unit) {
    Column(Modifier.widthIn(max = 320.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
        Label(stringResource(error.text()), TextStyles.Body.copy(textAlign = TextAlign.Center), Colors.Label)
        Way(error, tryAgain, signIn, Modifier.startFocus())
    }
}

/**
 * A problem and the way out of it, in one line. Leaves the [page] as it is, and Down goes back to it. The remote would not find it
 * by its position, because a page is as big as the screen.
 */
@Composable
fun Notice(error: CoreException, page: FocusRequester, tryAgain: () -> Unit, signIn: () -> Unit, modifier: Modifier = Modifier) {
    /** The button goes away, and the remote must not */
    fun again() {
        page.requestFocus()
        tryAgain()
    }

    Row(
        modifier
            .focusProperties { down = page }
            .background(Colors.Surface, CircleShape)
            .padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Label(stringResource(error.text()), TextStyles.Status, Colors.Text)
        Way(error, ::again, signIn)
    }
}

/** The way out of a problem: only signing in helps a user whose sign-in ended */
@Composable
private fun Way(error: CoreException, tryAgain: () -> Unit, signIn: () -> Unit, modifier: Modifier = Modifier) {
    val (text, press) = when (error) {
        is CoreException.Unauthorized -> Shared.string.sign_in_sign_in to signIn
        else -> Shared.string.try_again to tryAgain
    }
    GlassButton(stringResource(text), press, size = ButtonSize.Small, modifier = modifier)
}
