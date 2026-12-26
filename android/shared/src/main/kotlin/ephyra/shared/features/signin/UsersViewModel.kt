package ephyra.shared.features.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Account
import ephyra.core.Server
import ephyra.shared.core.Accounts
import ephyra.shared.core.Servers
import ephyra.shared.features.Retry
import ephyra.shared.features.asUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/** Who can be watching. A new user signs in to one of the [servers], the newest first. There is none before the first one is added */
data class SignInChoices(val accounts: List<Account>, val servers: List<Server>)

/** Everyone who signed in on this device. Loads again each time the page shows */
class UsersViewModel(accounts: Accounts, servers: Servers) : ViewModel() {
    private val retry = Retry()

    val choices = flow { emit(SignInChoices(accounts.saved(), servers.saved().asReversed())) }
        .asUiState(viewModelScope, retry.requests)

    fun retry() = retry.request()
}
