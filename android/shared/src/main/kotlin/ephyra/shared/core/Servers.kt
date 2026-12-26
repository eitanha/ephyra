package ephyra.shared.core

import ephyra.core.CoreException
import ephyra.core.CoreServersInterface
import ephyra.core.Server
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The servers this device knows */
class Servers(
    private val core: CoreServersInterface,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** The ones that were added before, the newest last */
    @Throws(CoreException::class)
    suspend fun saved(): List<Server> = withContext(dispatcher) { core.saved() }

    /** Finds the server at an address as a person types it: the scheme and the port can be missing */
    @Throws(CoreException::class)
    suspend fun add(address: String): Server = withContext(dispatcher) { core.add(address) }

    /** Fails when a server that was added before does not answer now */
    @Throws(CoreException::class)
    suspend fun checkConnection(serverId: String) = withContext(dispatcher) { core.checkConnection(serverId) }
}
