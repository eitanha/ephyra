package ephyra.shared.features.signin

import androidx.annotation.StringRes
import ephyra.shared.R
import ephyra.shared.ui.format.text

/** What the button says. Once it is done the page is about to leave, so the text stays */
@StringRes
fun AddServerState.buttonText() = when (this) {
    AddServerState.Connecting, is AddServerState.Added -> R.string.add_server_connecting
    else -> R.string.add_server_connect
}

/** What the page says under the address */
@StringRes
fun AddServerState.errorText() = when (this) {
    is AddServerState.Failed -> error.text(notFound = R.string.error_no_server)
    else -> null
}

/** What the button says, by the same rule */
@StringRes
fun PasswordState.buttonText() = when (this) {
    PasswordState.Checking, is PasswordState.Accepted -> R.string.sign_in_checking
    else -> R.string.sign_in_sign_in
}

/** What the page says under the password */
@StringRes
fun PasswordState.errorText() = when (this) {
    is PasswordState.Failed -> error.text(unauthorized = R.string.error_wrong_password)
    else -> null
}
