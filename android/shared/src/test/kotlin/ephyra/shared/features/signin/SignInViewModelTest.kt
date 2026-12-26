package ephyra.shared.features.signin

import androidx.lifecycle.viewModelScope
import ephyra.core.Account
import ephyra.core.CoreAccountsInterface
import ephyra.core.CoreException
import ephyra.core.CoreServersInterface
import ephyra.core.NoHandle
import ephyra.core.QuickConnect
import ephyra.core.Server
import ephyra.core.SignInOptions
import ephyra.shared.core.Accounts
import ephyra.shared.core.Servers
import java.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

private val Home = Server("1", "Home", listOf("http://home.lan:8096"))
private val Alice = Account("1/a", "alice", image = null, Home)

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {
    private val main = StandardTestDispatcher()
    private val core = FakeAccounts()

    @Before fun start() = Dispatchers.setMain(main)

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `shows a new code when the old one is too old`() = test { viewModel ->
        assertEquals(Home, viewModel.state.value.server)
        assertEquals(QuickConnectState.Waiting("1", 10.minutes), viewModel.state.value.quickConnect)

        advanceTimeBy(8.seconds)
        assertEquals(QuickConnectState.Waiting("1", 10.minutes - 7.seconds), viewModel.state.value.quickConnect)

        advanceTimeBy(10.minutes - 8.seconds)
        runCurrent()
        assertEquals(QuickConnectState.Waiting("2", 10.minutes), viewModel.state.value.quickConnect)
    }

    @Test
    fun `a code goes on while the user approves it in another app`() = runTest(main) {
        val viewModel = SignInViewModel(Accounts(core, main), Servers(FakeServers, main), Home.id)
        val page = launch { viewModel.state.collect {} }
        runCurrent()
        page.cancel()

        advanceTimeBy(1.minutes)
        core.approved.complete(Alice)
        runCurrent()

        assertEquals(Alice, viewModel.state.value.account)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun `an approved code signs in`() = test { viewModel ->
        core.approved.complete(Alice)
        runCurrent()

        assertEquals(Alice, viewModel.state.value.account)
    }

    @Test
    fun `asks again by itself after a problem`() {
        val problem = CoreException.Unreachable("refused")
        core.options = { throw problem }

        test { viewModel ->
            assertEquals(QuickConnectState.Failed(problem), viewModel.state.value.quickConnect)

            core.options = { SignInOptions(quickConnect = true) }
            advanceTimeBy(6.seconds)
            assertEquals("1", (viewModel.state.value.quickConnect as QuickConnectState.Waiting).code)
        }
    }

    @Test
    fun `knows whether the server answers`() {
        assertNull(SignInState().isReachable)
        core.options = { throw CoreException.Unreachable("refused") }

        test { viewModel ->
            assertEquals(false, viewModel.state.value.isReachable)

            core.options = { SignInOptions(quickConnect = false) }
            advanceTimeBy(6.seconds)
            assertEquals(true, viewModel.state.value.isReachable)
        }
    }

    @Test
    fun `leaves Quick Connect out when the server has it off`() {
        core.options = { SignInOptions(quickConnect = false) }

        test { viewModel -> assertEquals(QuickConnectState.Disabled, viewModel.state.value.quickConnect) }
    }

    @Test
    fun `a password signs in, and a wrong one says so`() = test { viewModel ->
        viewModel.signIn("alice", "wrong")
        runCurrent()
        assertEquals(PasswordState.Failed(core.wrong), viewModel.state.value.password)
        assertNull(viewModel.state.value.account)

        viewModel.signIn("alice", "correct")
        runCurrent()
        assertEquals(Alice, viewModel.state.value.account)
    }

    private fun test(check: TestScope.(SignInViewModel) -> Unit) = runTest(main) {
        val accounts = Accounts(core, main)
        val viewModel = SignInViewModel(accounts, Servers(FakeServers, main), Home.id)
        backgroundScope.launch { viewModel.state.toList(mutableListOf()) }
        runCurrent()

        check(viewModel)
    }

    private object FakeServers : CoreServersInterface {
        override suspend fun saved() = listOf(Home)
        override suspend fun add(address: String) = Home
        override suspend fun checkConnection(serverId: String) = error("not needed")
    }

    /** Alice's password is "correct" */
    private class FakeAccounts : CoreAccountsInterface {
        private var codes = 0
        var options = { SignInOptions(quickConnect = true) }
        val approved = CompletableDeferred<Account>()
        val wrong = CoreException.Unauthorized("no")

        override suspend fun signInOptions(serverId: String) = options()

        override suspend fun signIn(serverId: String, username: String, password: String) =
            if (password == "correct") Alice else throw wrong

        override suspend fun startQuickConnect(serverId: String) = FakeCode((++codes).toString(), approved)
        override suspend fun saved() = listOf(Alice)
        override suspend fun signOut(accountId: String) = Unit
        override suspend fun forgetServer(serverId: String) = error("not needed")
    }

    private class FakeCode(private val code: String, private val approved: CompletableDeferred<Account>) :
        QuickConnect(NoHandle) {
        override fun code() = code
        override fun lifetime(): Duration = Duration.ofMinutes(10)
        override suspend fun waitForApproval() = approved.await()
    }
}
