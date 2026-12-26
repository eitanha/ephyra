package ephyra.shared.features.signin

import ephyra.core.Server
import ephyra.shared.features.signin.SignInDestination.AddServer
import ephyra.shared.features.signin.SignInDestination.SelectServer
import ephyra.shared.features.signin.SignInDestination.SignIn
import ephyra.shared.features.signin.SignInDestination.Users
import ephyra.shared.navigation.OpenScreens
import ephyra.shared.navigation.firstVisits
import org.junit.Assert.assertEquals
import org.junit.Test

class SignInDestinationTest {
    private val home = Server("home", "Home", listOf("http://home.lan"))
    private val cabin = Server("cabin", "Cabin", listOf("http://cabin.lan"))
    private var open = opened(Users)

    @Test
    fun `Back from signing in leads to the list the server was chosen in, and then to who is watching`() {
        open.openAddUser(Users, listOf(home, cabin))
        val list = open.list.last()
        open.open(SelectServer, SignIn("home"))

        open.close(SignIn("home"))
        assertEquals(list, open.list.last())
        open.close(SelectServer)
        assertOpen(Users)
    }

    @Test
    fun `changing the server returns to the list, however often`() {
        open.openAddUser(Users, listOf(home, cabin))
        val list = open.list.last()

        for (server in listOf("home", "cabin", "home")) {
            open.open(SelectServer, SignIn(server))
            open.openServerSelection(SignIn(server))
            assertOpen(Users, SelectServer)
            assertEquals(list, open.list.last())
        }
    }

    @Test
    fun `with one server there is no list on the way, and changing the server leads to it`() {
        open.openAddUser(Users, listOf(home))
        assertOpen(Users, SignIn("home"))

        open.openServerSelection(SignIn("home"))
        assertOpen(Users, SelectServer)
    }

    @Test
    fun `Back from signing in to a new server leads to the list it was added from`() {
        open.openAddUser(Users, listOf(home, cabin))
        open.open(SelectServer, AddServer)
        open.openSignIn(AddServer, "new")
        assertOpen(Users, SelectServer, SignIn("new"))
    }

    @Test
    fun `Back from signing in to the very first server leads to who is watching`() {
        open = opened(AddServer)
        open.openSignIn(AddServer, "home")
        assertOpen(Users, SignIn("home"))
    }

    private fun opened(screen: SignInDestination) = OpenScreens(mutableListOf(*firstVisits(screen)))
    private fun assertOpen(vararg screens: SignInDestination) = assertEquals(screens.toList(), open.list.map { it.screen })
}
