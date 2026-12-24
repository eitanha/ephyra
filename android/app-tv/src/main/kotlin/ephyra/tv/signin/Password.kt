package ephyra.tv.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.shared.core.text
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.signin.PasswordState
import ephyra.tv.R
import ephyra.tv.components.ButtonSize
import ephyra.tv.components.GlassButton
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

private val UsernameKeyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next)
private val PasswordKeyboard = KeyboardOptions(
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Password,
    imeAction = ImeAction.Go,
)

/** Signing in with a username and password, the right half of the page */
@Composable
fun Password(
    state: PasswordState,
    signIn: (String, String) -> Unit,
    changeServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val username = rememberTextFieldState()
    val password = remember { TextFieldState() } // Not saved, so Android never gets a copy of it
    val focus = LocalFocusManager.current
    val enter = { signIn(username.text.toString(), password.text.toString()) }

    Column(modifier, Arrangement.spacedBy(12.dp)) {
        Label(
            stringResource(R.string.sign_in_with_password),
            TextStyles.SectionTitle,
            Colors.Text,
            modifier = Modifier.semantics { heading() },
        )
        Field(
            stringResource(Shared.string.sign_in_username),
            username,
            UsernameKeyboard,
            enter = { focus.moveFocus(FocusDirection.Down) },
            modifier = Modifier.startFocus(),
        )
        Field(
            stringResource(Shared.string.sign_in_password),
            password,
            PasswordKeyboard,
            enter,
            problem = problem(state),
            secret = true,
        )
        PrimaryButton(signInText(state), enter, modifier = Modifier.padding(top = 4.dp).fillMaxWidth())
        GlassButton(
            stringResource(R.string.sign_in_change_server),
            changeServer,
            Shared.drawable.ic_server,
            ButtonSize.Medium,
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun problem(state: PasswordState) = when (state) {
    is PasswordState.Failed -> stringResource(state.problem.text(unauthorized = Shared.string.problem_wrong_password))
    else -> null
}

@Composable
private fun signInText(state: PasswordState) = when (state) {
    PasswordState.Checking -> stringResource(Shared.string.sign_in_checking)
    else -> stringResource(Shared.string.sign_in_sign_in)
}
