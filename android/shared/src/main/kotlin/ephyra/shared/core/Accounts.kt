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
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    @Throws(CoreException::class)
    suspend fun remembered(): List<Account> = withContext(background) { core.saved() }

    @Throws(CoreException::class)
    suspend fun options(server: String): SignInOptions = withContext(background) { core.signInOptions(server) }

    @Throws(CoreException::class)
    suspend fun signIn(server: String, username: String, password: String): Account =
        withContext(background) { core.signIn(server, username, password) }

    @Throws(CoreException::class)
    suspend fun quickConnect(server: String): QuickConnectCode =
        withContext(background) { QuickConnectCode(core.startQuickConnect(server), background) }

    @Throws(CoreException::class)
    suspend fun signOut(account: String) = withContext(background) { core.signOut(account) }

    /** Signs out everyone who is on that server, and forgets it */
    @Throws(CoreException::class)
    suspend fun forgetServer(server: String) = withContext(background) { core.forgetServer(server) }
}

/** A code to show. The user approves it on a device where they are signed in */
class QuickConnectCode(private val core: QuickConnectInterface, private val background: CoroutineDispatcher) {
    val code: String = core.code()
    val lasts: Duration = core.lifetime().toKotlinDuration()

    /** Waits for the approval, then signs in. Null when the code is too old */
    @Throws(CoreException::class)
    suspend fun approved(): Account? = withContext(background) {
        try {
            core.waitForApproval()
        } catch (_: CoreException.NotFound) {
            null
        }
    }
}
