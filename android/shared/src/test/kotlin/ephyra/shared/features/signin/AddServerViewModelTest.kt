package ephyra.shared.features.signin

import ephyra.core.CoreException
import ephyra.core.CoreServersInterface
import ephyra.core.Server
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
class AddServerViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeServers()
    private val viewModel = AddServerViewModel(Servers(core, main))

    @Before fun start() = Dispatchers.setMain(main)

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `shows the server once it answers`() = runTest(main) {
        val home = Server("1", "Home", listOf("http://home.lan:8096"))
        assertEquals(AddServerState.Idle, viewModel.state.value)

        viewModel.connect("home.lan")
        assertEquals(AddServerState.Connecting, viewModel.state.value)

        core.answer.complete(home)
        assertEquals(AddServerState.Added(home), viewModel.state.value)
    }

    @Test
    fun `shows a problem, and can try again`() = runTest(main) {
        val problem = CoreException.Unreachable("refused")

        viewModel.connect("home.lan")
        core.answer.completeExceptionally(problem)
        assertEquals(AddServerState.Failed(problem), viewModel.state.value)

        core.answer = CompletableDeferred()
        viewModel.connect("home.lan")
        assertEquals(AddServerState.Connecting, viewModel.state.value)
    }

    @Test
    fun `pressing twice asks once`() = runTest(main) {
        viewModel.connect("home.lan")
        viewModel.connect("home.lan")

        assertEquals(listOf("home.lan"), core.asked)
    }

    private class FakeServers : CoreServersInterface {
        val asked = mutableListOf<String>()
        var answer = CompletableDeferred<Server>()

        override suspend fun saved() = emptyList<Server>()

        override suspend fun add(address: String): Server {
            asked += address
            return answer.await()
        }

        override suspend fun checkConnection(serverId: String) = error("not needed")
    }
}
