package ephyra.shared.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Account
import ephyra.core.CoreException
import ephyra.core.Server
import ephyra.shared.core.Accounts
import ephyra.shared.core.Servers
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the password half of the sign-in page shows */
sealed interface PasswordState {
    data object Waiting : PasswordState
    data object Checking : PasswordState
    data class Failed(val problem: CoreException) : PasswordState
    data class Accepted(val account: Account) : PasswordState
}

data class SignInState(
    val server: Server? = null,
    val quickConnect: QuickConnectState = QuickConnectState.Loading,
    val password: PasswordState = PasswordState.Waiting,
) {
    /** Whether the server does, which Quick Connect finds out first. Null until it is known */
    val answers: Boolean?
        get() = when (quickConnect) {
            QuickConnectState.Loading -> null
            is QuickConnectState.Failed -> false
            else -> true
        }

    /** Who signed in, in either way */
    val account: Account?
        get() = (quickConnect as? QuickConnectState.Approved)?.account ?: (password as? PasswordState.Accepted)?.account
}

/** As long as a code lasts. On a phone the user leaves the app to approve it, and comes back to the same one */
private val AWAY = 10.minutes

/** Signs a user in to one server, with a Quick Connect code or a password */
class SignInViewModel(private val accounts: Accounts, servers: Servers, private val id: String) : ViewModel() {
    private val server = MutableStateFlow<Server?>(null)
    private val password = MutableStateFlow<PasswordState>(PasswordState.Waiting)

    val state: StateFlow<SignInState> = combine(
        server.onStart { server.value = servers.remembered().find { it.id == id } },
        quickConnect(accounts, id).onStart { emit(QuickConnectState.Loading) },
        password,
        ::SignInState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(AWAY), SignInState())

    fun signIn(username: String, typed: String) {
        if (password.value == PasswordState.Checking) return
        password.value = PasswordState.Checking

        viewModelScope.launch { password.value = check(username, typed) }
    }

    private suspend fun check(username: String, typed: String) = try {
        PasswordState.Accepted(accounts.signIn(id, username, typed))
    } catch (problem: CoreException) {
        PasswordState.Failed(problem)
    }
}
