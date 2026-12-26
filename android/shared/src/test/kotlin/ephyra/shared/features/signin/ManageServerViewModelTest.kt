package ephyra.shared.features.signin

import ephyra.core.Account
import ephyra.core.CoreAccountsInterface
import ephyra.core.CoreException
import ephyra.core.CoreServersInterface
import ephyra.core.Server
import ephyra.shared.core.Accounts
import ephyra.shared.core.Servers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ManageServerViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeAccounts()

    @Before fun start() = Dispatchers.setMain(main)

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `says who is signed in on this server, and not on another`() = runTest(main) {
        assertEquals(ManageServerState(Home, listOf("alice", "bob")), manage(Home).state.value)
        assertEquals(ManageServerState(Cabin), manage(Cabin).state.value)
    }

    @Test
    fun `is deleted once, however often it is pressed`() = runTest(main) {
        val viewModel = manage(Home)

        viewModel.delete()
        viewModel.delete()
        assertEquals(true, viewModel.state.value.isDeleting)
        assertEquals(false, viewModel.state.value.isDeleted)

        core.forgets.complete(Unit)
        assertEquals(true, viewModel.state.value.isDeleted)
        assertEquals(listOf(Home.id), core.asked)
    }

    @Test
    fun `can be tried again after a problem`() = runTest(main) {
        val problem = CoreException.Internal("the disk is full")
        val viewModel = manage(Home)

        viewModel.delete()
        core.forgets.completeExceptionally(problem)

        assertEquals(ManageServerState(Home, listOf("alice", "bob"), error = problem), viewModel.state.value)
    }

    private fun manage(server: Server) = ManageServerViewModel(Accounts(core, main), Servers(FakeServers, main), server.id)

    private object FakeServers : CoreServersInterface {
        override suspend fun saved() = listOf(Home, Cabin)
        override suspend fun add(address: String) = error("not needed")
        override suspend fun checkConnection(serverId: String) = error("not needed")
    }

    private class FakeAccounts : CoreAccountsInterface {
        val forgets = CompletableDeferred<Unit>()
        val asked = mutableListOf<String>()

        override suspend fun forgetServer(serverId: String) {
            asked += serverId
            forgets.await()
        }

        override suspend fun saved() = listOf("alice", "bob").map { Account("1/$it", it, image = null, Home) }
        override suspend fun signInOptions(serverId: String) = error("not needed")
        override suspend fun signIn(serverId: String, username: String, password: String) = error("not needed")
        override suspend fun startQuickConnect(serverId: String) = error("not needed")
        override suspend fun signOut(accountId: String) = error("not needed")
    }

    private companion object {
        val Home = Server("1", "Home", listOf("http://home.lan:8096"))
        val Cabin = Server("2", "Cabin", listOf("http://cabin.lan:8096"))
    }
}
