package ephyra.shared.signin

import ephyra.core.Server
import ephyra.shared.navigation.OpenScreens
import ephyra.shared.navigation.firstVisits
import ephyra.shared.signin.SignInDestination.AddServer
import ephyra.shared.signin.SignInDestination.ChooseServer
import ephyra.shared.signin.SignInDestination.SignIn
import ephyra.shared.signin.SignInDestination.Users
import org.junit.Assert.assertEquals
import org.junit.Test

class SignInDestinationsTest {
    private val home = Server("home", "Home", listOf("http://home.lan"))
    private val cabin = Server("cabin", "Cabin", listOf("http://cabin.lan"))
    private var open = opened(Users)

    @Test
    fun `Back from signing in leads to the list the server was chosen in, and then to who is watching`() {
        open.addUser(Users, listOf(home, cabin))
        val list = open.list.last()
        open.open(ChooseServer, SignIn("home"))

        open.close(SignIn("home"))
        assertEquals(list, open.list.last())
        open.close(ChooseServer)
        assertOpen(Users)
    }

    @Test
    fun `changing the server returns to the list, however often`() {
        open.addUser(Users, listOf(home, cabin))
        val list = open.list.last()

        for (server in listOf("home", "cabin", "home")) {
            open.open(ChooseServer, SignIn(server))
            open.changeServer(SignIn(server))
            assertOpen(Users, ChooseServer)
            assertEquals(list, open.list.last())
        }
    }

    @Test
    fun `with one server there is no list on the way, and changing the server leads to it`() {
        open.addUser(Users, listOf(home))
        assertOpen(Users, SignIn("home"))

        open.changeServer(SignIn("home"))
        assertOpen(Users, ChooseServer)
    }

    @Test
    fun `Back from signing in to a new server leads to the list it was added from`() {
        open.addUser(Users, listOf(home, cabin))
        open.open(ChooseServer, AddServer)
        open.added(AddServer, "new")
        assertOpen(Users, ChooseServer, SignIn("new"))
    }

    @Test
    fun `Back from signing in to the very first server leads to who is watching`() {
        open = opened(AddServer)
        open.added(AddServer, "home")
        assertOpen(Users, SignIn("home"))
    }

    private fun opened(screen: SignInDestination) = OpenScreens(mutableListOf(*firstVisits(screen)))
    private fun assertOpen(vararg screens: SignInDestination) = assertEquals(screens.toList(), open.list.map { it.screen })
}
