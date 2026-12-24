package ephyra.shared.core

import ephyra.core.Account
import ephyra.core.CoreException
import ephyra.core.CoreSessionInterface
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The open account */
class Session(
    private val core: CoreSessionInterface,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    /** The account, as the server has it now */
    @Throws(CoreException::class)
    suspend fun account(): Account = withContext(background) { core.account() }
}
