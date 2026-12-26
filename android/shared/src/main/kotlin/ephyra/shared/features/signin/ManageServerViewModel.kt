package ephyra.shared.features.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.Server
import ephyra.shared.core.Accounts
import ephyra.shared.core.Servers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [userNames] are the names of who is signed in there. [isDeleting] takes a moment when the server does not answer */
data class ManageServerState(
    val server: Server? = null,
    val userNames: List<String> = emptyList(),
    val isDeleting: Boolean = false,
    val error: CoreException? = null,
    val isDeleted: Boolean = false,
)

/** One server that this device knows, which can be deleted */
class ManageServerViewModel(private val accounts: Accounts, servers: Servers, private val serverId: String) : ViewModel() {
    private val mutableState = MutableStateFlow(ManageServerState())
    val state: StateFlow<ManageServerState> = mutableState.asStateFlow()

    init {
        launchCatching {
            val server = servers.saved().find { it.id == serverId }
            val userNames = accounts.saved().filter { it.server.id == serverId }.map { it.name }
            mutableState.value = ManageServerState(server, userNames, isDeleted = server == null)
        }
    }

    fun delete() {
        if (mutableState.value.isDeleting) return
        mutableState.update { it.copy(isDeleting = true, error = null) }

        launchCatching {
            accounts.forgetServer(serverId)
            mutableState.update { it.copy(isDeleted = true) }
        }
    }

    private fun launchCatching(work: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                work()
            } catch (error: CoreException) {
                mutableState.update { it.copy(isDeleting = false, error = error) }
            }
        }
    }
}
