package ephyra.shared.features.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.Server
import ephyra.shared.core.Servers
import ephyra.shared.features.Retry
import ephyra.shared.features.asUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** A server that was added before. [isReachable] is null until it is known whether it does now */
data class ServerStatus(val server: Server, val isReachable: Boolean? = null)

/** The servers to sign in to, the newest first. Asks all of them each time the page shows */
class ServersViewModel(private val servers: Servers) : ViewModel() {
    private val retry = Retry()

    val statuses = flow {
        val all = servers.saved().asReversed()
        emit(all.map { ServerStatus(it) })
        emitAll(combine(all.map(::serverStatus)) { it.toList() })
    }.asUiState(viewModelScope, retry.requests)

    fun retry() = retry.request()

    private fun serverStatus(server: Server): Flow<ServerStatus> = flow {
        emit(ServerStatus(server))
        emit(ServerStatus(server, isReachable(server)))
    }

    private suspend fun isReachable(server: Server) = try {
        servers.checkConnection(server.id)
        true
    } catch (_: CoreException) {
        false
    }
}
