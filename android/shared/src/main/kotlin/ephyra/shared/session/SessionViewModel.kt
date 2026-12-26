package ephyra.shared.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Account
import ephyra.core.ClientInterface
import ephyra.shared.core.Accounts
import ephyra.shared.core.Session
import ephyra.shared.core.asUiState
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Who is watching. [place] is where they are in the list of users, which chooses their color */
data class Viewer(val account: Account, val place: Int)

/** The open account. Its session closes when the signed-in screens are gone */
class SessionViewModel(client: ClientInterface, accounts: Accounts, state: SavedStateHandle) : ViewModel() {
    /** Its id */
    val account: String = checkNotNull(state[ACCOUNT]) { "no account to open" }

    private val core = client.openSession(account)

    val session = Session(core)

    /** For the bar at the top of every page */
    val viewer = flow {
        val everyone = accounts.remembered().map { it.id }
        emitAll(session.account().map { Viewer(it, maxOf(0, everyone.indexOf(it.id))) })
    }.asUiState(viewModelScope, session.retry.pressed)

    override fun onCleared() = core.close()

    companion object {
        /** The account's id, in what opens the signed-in screens. Android keeps it when it kills the app */
        const val ACCOUNT = "account"
    }
}
