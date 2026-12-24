package ephyra.shared.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.Server
import ephyra.shared.core.Servers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How far adding a server is */
sealed interface AddServerState {
    data object Waiting : AddServerState
    data object Connecting : AddServerState
    data class Failed(val problem: CoreException) : AddServerState
    data class Added(val server: Server) : AddServerState
}

/** Adds the server at the address the user typed */
class AddServerViewModel(private val servers: Servers) : ViewModel() {
    private val current = MutableStateFlow<AddServerState>(AddServerState.Waiting)
    val state: StateFlow<AddServerState> = current.asStateFlow()

    fun connect(address: String) {
        if (current.value == AddServerState.Connecting) return
        current.value = AddServerState.Connecting

        viewModelScope.launch { current.value = add(address) }
    }

    private suspend fun add(address: String) = try {
        AddServerState.Added(servers.add(address))
    } catch (problem: CoreException) {
        AddServerState.Failed(problem)
    }
}
