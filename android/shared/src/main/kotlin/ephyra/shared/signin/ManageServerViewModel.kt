package ephyra.shared.signin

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

/** [users] are the names of who is signed in there. [deleting] takes a moment when the server does not answer */
data class ManageServerState(
    val server: Server? = null,
    val users: List<String> = emptyList(),
    val deleting: Boolean = false,
    val problem: CoreException? = null,
    val deleted: Boolean = false,
)

/** One server that this device knows, which can be deleted */
class ManageServerViewModel(private val accounts: Accounts, servers: Servers, private val id: String) : ViewModel() {
    private val current = MutableStateFlow(ManageServerState())
    val state: StateFlow<ManageServerState> = current.asStateFlow()

    init {
        attempt {
            val server = servers.remembered().find { it.id == id }
            val users = accounts.remembered().filter { it.server.id == id }.map { it.name }
            current.value = ManageServerState(server, users, deleted = server == null)
        }
    }

    fun delete() {
        if (current.value.deleting) return
        current.update { it.copy(deleting = true, problem = null) }

        attempt {
            accounts.forgetServer(id)
            current.update { it.copy(deleted = true) }
        }
    }

    private fun attempt(work: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                work()
            } catch (problem: CoreException) {
                current.update { it.copy(deleting = false, problem = problem) }
            }
        }
    }
}
