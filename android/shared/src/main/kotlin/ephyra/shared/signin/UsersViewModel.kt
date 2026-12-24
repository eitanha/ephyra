package ephyra.shared.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Account
import ephyra.core.Server
import ephyra.shared.core.Accounts
import ephyra.shared.core.Servers
import ephyra.shared.core.asUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/** Who can be watching. A new user signs in to one of the [servers], the newest first. There is none before the first one is added */
data class Users(val accounts: List<Account>, val servers: List<Server>)

/** Everyone who signed in on this device. Loads again each time the page shows */
class UsersViewModel(accounts: Accounts, servers: Servers) : ViewModel() {
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val users = flow { emit(Users(accounts.remembered(), servers.remembered().asReversed())) }
        .asUiState(viewModelScope, again)

    fun tryAgain() {
        again.tryEmit(Unit)
    }
}
