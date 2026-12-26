package ephyra.shared.features.signin

import ephyra.core.CoreException
import ephyra.core.CoreServersInterface
import ephyra.core.Server
import ephyra.shared.core.Servers
import ephyra.shared.features.UiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServersViewModelTest {
    private val main = UnconfinedTestDispatcher()

    @Before fun start() = Dispatchers.setMain(main)

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `shows every server at once, and then which ones answer`() = runTest(main) {
        val core = FakeServers()
        val known = ServersViewModel(Servers(core, main)).statuses
        backgroundScope.launch { known.collect {} }
        assertEquals(UiState(listOf(ServerStatus(Cabin), ServerStatus(Home))), known.value)

        core.home.complete(Unit)
        assertEquals(UiState(listOf(ServerStatus(Cabin), ServerStatus(Home, isReachable = true))), known.value)

        core.cabin.completeExceptionally(CoreException.Unreachable("refused"))
        assertEquals(UiState(listOf(ServerStatus(Cabin, isReachable = false), ServerStatus(Home, isReachable = true))), known.value)
    }

    private class FakeServers : CoreServersInterface {
        val home = CompletableDeferred<Unit>()
        val cabin = CompletableDeferred<Unit>()

        override suspend fun saved() = listOf(Home, Cabin)
        override suspend fun add(address: String) = error("not needed")
        override suspend fun checkConnection(serverId: String) = if (serverId == Home.id) home.await() else cabin.await()
    }

    private companion object {
        val Home = Server("1", "Home", listOf("http://home.lan:8096"))
        val Cabin = Server("2", "Cabin", listOf("http://cabin.lan:8096"))
    }
}
