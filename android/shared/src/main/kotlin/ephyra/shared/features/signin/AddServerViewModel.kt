package ephyra.shared.features.signin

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
    data object Idle : AddServerState
    data object Connecting : AddServerState
    data class Failed(val error: CoreException) : AddServerState
    data class Added(val server: Server) : AddServerState
}

/** Adds the server at the address the user typed */
class AddServerViewModel(private val servers: Servers) : ViewModel() {
    private val mutableState = MutableStateFlow<AddServerState>(AddServerState.Idle)
    val state: StateFlow<AddServerState> = mutableState.asStateFlow()

    fun connect(address: String) {
        if (mutableState.value == AddServerState.Connecting) return
        mutableState.value = AddServerState.Connecting

        viewModelScope.launch { mutableState.value = add(address) }
    }

    private suspend fun add(address: String) = try {
        AddServerState.Added(servers.add(address))
    } catch (error: CoreException) {
        AddServerState.Failed(error)
    }
}
