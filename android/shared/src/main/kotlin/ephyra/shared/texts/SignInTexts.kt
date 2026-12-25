package ephyra.shared.texts

import androidx.annotation.StringRes
import ephyra.shared.R
import ephyra.shared.core.text
import ephyra.shared.signin.AddServerState
import ephyra.shared.signin.PasswordState

/** What the button says. Once it is done the page is about to leave, so the text stays */
@StringRes
fun AddServerState.button() = when (this) {
    AddServerState.Connecting, is AddServerState.Added -> R.string.add_server_connecting
    else -> R.string.add_server_connect
}

/** What the page says under the address */
@StringRes
fun AddServerState.problem() = when (this) {
    is AddServerState.Failed -> problem.text(notFound = R.string.problem_no_server)
    else -> null
}

/** What the button says, by the same rule */
@StringRes
fun PasswordState.button() = when (this) {
    PasswordState.Checking, is PasswordState.Accepted -> R.string.sign_in_checking
    else -> R.string.sign_in_sign_in
}

/** What the page says under the password */
@StringRes
fun PasswordState.problem() = when (this) {
    is PasswordState.Failed -> problem.text(unauthorized = R.string.problem_wrong_password)
    else -> null
}
