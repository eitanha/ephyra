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
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    /** Finds the server at an address as a person types it: the scheme and the port can be missing */
    @Throws(CoreException::class)
    suspend fun add(address: String): Server = withContext(background) { core.add(address) }
}
