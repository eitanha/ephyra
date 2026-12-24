package ephyra.shared.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import ephyra.core.ClientInterface
import ephyra.shared.core.Session

/** The open account. Its session closes when the signed-in screens are gone */
class SessionViewModel(client: ClientInterface, state: SavedStateHandle) : ViewModel() {
    private val core = client.open(checkNotNull(state[ACCOUNT]) { "no account to open" })

    val session = Session(core)

    override fun onCleared() = core.close()

    companion object {
        /** The account's id, in what opens the signed-in screens. Android keeps it when it kills the app */
        const val ACCOUNT = "account"
    }
}
