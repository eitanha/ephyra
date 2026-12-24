package ephyra.shared.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.Server
import ephyra.shared.core.Servers
import ephyra.shared.core.asUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** A server that was added before. [answers] is null until it is known whether it does now */
data class KnownServer(val server: Server, val answers: Boolean? = null)

/** The servers to sign in to, the newest first. Asks all of them each time the page shows */
class ServersViewModel(private val servers: Servers) : ViewModel() {
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val known = flow {
        val all = servers.remembered().asReversed()
        emit(all.map { KnownServer(it) })
        emitAll(combine(all.map(::asked)) { it.toList() })
    }.asUiState(viewModelScope, again)

    fun tryAgain() {
        again.tryEmit(Unit)
    }

    private fun asked(server: Server): Flow<KnownServer> = flow {
        emit(KnownServer(server))
        emit(KnownServer(server, answers(server)))
    }

    private suspend fun answers(server: Server) = try {
        servers.check(server.id)
        true
    } catch (_: CoreException) {
        false
    }
}
