package ephyra.shared.features

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Account
import ephyra.core.ClientInterface
import ephyra.shared.core.Accounts
import ephyra.shared.core.Session
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Who is watching. [index] is where they are in the list of users, which chooses their color */
data class CurrentUser(val account: Account, val index: Int)

/** The open account. Its session closes when the signed-in screens are gone */
class SessionViewModel(client: ClientInterface, accounts: Accounts, savedState: SavedStateHandle) : ViewModel() {
    val accountId: String = checkNotNull(savedState[ACCOUNT]) { "no account to open" }

    private val core = client.openSession(accountId)

    val session = Session(core)
    val retry = Retry()

    /** For the bar at the top of every page */
    val currentUser = flow {
        val accountIds = accounts.saved().map { it.id }
        emitAll(session.account().map { CurrentUser(it, maxOf(0, accountIds.indexOf(it.id))) })
    }.asUiState(viewModelScope, retry.requests)

    override fun onCleared() = core.close()

    companion object {
        /** The account's id, in what opens the signed-in screens. Android keeps it when it kills the app */
        const val ACCOUNT = "account"
    }
}
