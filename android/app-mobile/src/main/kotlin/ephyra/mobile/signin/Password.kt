package ephyra.mobile.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ephyra.mobile.R
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.PrimaryButton
import ephyra.shared.R as Shared
import ephyra.shared.core.text
import ephyra.shared.signin.PasswordState

private val UsernameKeyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next)
private val PasswordKeyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go)

/** Signing in with a username and password. [useCode] is null when the server has no Quick Connect */
@Composable
fun Password(
    state: PasswordState,
    username: TextFieldState,
    signIn: (String, String) -> Unit,
    useCode: (() -> Unit)?,
    server: @Composable () -> Unit,
    back: () -> Unit,
) {
    val password = remember { TextFieldState() } // Not saved, so Android never gets a copy of it
    val enter = { signIn(username.text.toString(), password.text.toString()) }

    SignInPage(back, { Ways(state, enter, useCode) }) {
        server()
        Title(stringResource(Shared.string.sign_in_sign_in), Modifier.padding(bottom = 20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Field(
                stringResource(Shared.string.sign_in_username),
                username,
                UsernameKeyboard,
                modifier = Modifier.semantics { contentType = ContentType.Username },
            )
            SecretField(
                stringResource(Shared.string.sign_in_password),
                password,
                PasswordKeyboard,
                enter,
                problem(state),
                Modifier.semantics { contentType = ContentType.Password },
            )
        }
    }
}

@Composable
private fun Ways(state: PasswordState, signIn: () -> Unit, useCode: (() -> Unit)?) {
    PrimaryButton(signInText(state), signIn, modifier = Modifier.fillMaxWidth())
    if (useCode != null) {
        GlassButton(stringResource(R.string.quick_connect_use), useCode, Shared.drawable.ic_quick_connect, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun problem(state: PasswordState) = when (state) {
    is PasswordState.Failed -> stringResource(state.problem.text(unauthorized = Shared.string.problem_wrong_password))
    else -> null
}

@Composable
private fun signInText(state: PasswordState) = when (state) {
    PasswordState.Checking, is PasswordState.Accepted -> stringResource(Shared.string.sign_in_checking)
    else -> stringResource(Shared.string.sign_in_sign_in)
}
