package ephyra.shared.core

import ephyra.core.Account
import ephyra.core.CoreAccountsInterface
import ephyra.core.CoreException
import ephyra.core.QuickConnectInterface
import ephyra.core.SignInOptions
import kotlin.time.Duration
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Signing in and out, and who did so on this device */
class Accounts(
    private val core: CoreAccountsInterface,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    @Throws(CoreException::class)
    suspend fun saved(): List<Account> = withContext(dispatcher) { core.saved() }

    @Throws(CoreException::class)
    suspend fun signInOptions(serverId: String): SignInOptions = withContext(dispatcher) { core.signInOptions(serverId) }

    @Throws(CoreException::class)
    suspend fun signIn(serverId: String, username: String, password: String): Account =
        withContext(dispatcher) { core.signIn(serverId, username, password) }

    @Throws(CoreException::class)
    suspend fun startQuickConnect(serverId: String): QuickConnectCode =
        withContext(dispatcher) { QuickConnectCode(core.startQuickConnect(serverId), dispatcher) }

    @Throws(CoreException::class)
    suspend fun signOut(accountId: String) = withContext(dispatcher) { core.signOut(accountId) }

    /** Signs out everyone who is on that server, and forgets it */
    @Throws(CoreException::class)
    suspend fun forgetServer(serverId: String) = withContext(dispatcher) { core.forgetServer(serverId) }
}

/** A code to show. The user approves it on a device where they are signed in */
class QuickConnectCode(private val core: QuickConnectInterface, private val dispatcher: CoroutineDispatcher) {
    val code: String = core.code()
    val lifetime: Duration = core.lifetime().toKotlinDuration()

    /** Waits for the approval, then signs in. Null when the code is too old */
    @Throws(CoreException::class)
    suspend fun waitForApproval(): Account? = withContext(dispatcher) {
        try {
            core.waitForApproval()
        } catch (_: CoreException.NotFound) {
            null
        }
    }
}
