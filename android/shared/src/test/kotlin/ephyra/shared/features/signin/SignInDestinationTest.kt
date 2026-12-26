package ephyra.shared.features.signin

import ephyra.core.Server
import ephyra.shared.features.signin.SignInDestination.AddServer
import ephyra.shared.features.signin.SignInDestination.SelectServer
import ephyra.shared.features.signin.SignInDestination.SignIn
import ephyra.shared.features.signin.SignInDestination.Users
import ephyra.shared.navigation.Navigator
import ephyra.shared.navigation.initialEntries
import org.junit.Assert.assertEquals
import org.junit.Test

class SignInDestinationTest {
    private val home = Server("home", "Home", listOf("http://home.lan"))
    private val cabin = Server("cabin", "Cabin", listOf("http://cabin.lan"))
    private var navigator = opened(Users)

    @Test
    fun `Back from signing in leads to the list the server was chosen in, and then to who is watching`() {
        navigator.openAddUser(Users, listOf(home, cabin))
        val list = navigator.entries.last()
        navigator.navigate(SelectServer, SignIn("home"))

        navigator.goBack(SignIn("home"))
        assertEquals(list, navigator.entries.last())
        navigator.goBack(SelectServer)
        assertOpen(Users)
    }

    @Test
    fun `changing the server returns to the list, however often`() {
        navigator.openAddUser(Users, listOf(home, cabin))
        val list = navigator.entries.last()

        for (server in listOf("home", "cabin", "home")) {
            navigator.navigate(SelectServer, SignIn(server))
            navigator.openServerSelection(SignIn(server))
            assertOpen(Users, SelectServer)
            assertEquals(list, navigator.entries.last())
        }
    }

    @Test
    fun `with one server there is no list on the way, and changing the server leads to it`() {
        navigator.openAddUser(Users, listOf(home))
        assertOpen(Users, SignIn("home"))

        navigator.openServerSelection(SignIn("home"))
        assertOpen(Users, SelectServer)
    }

    @Test
    fun `Back from signing in to a new server leads to the list it was added from`() {
        navigator.openAddUser(Users, listOf(home, cabin))
        navigator.navigate(SelectServer, AddServer)
        navigator.openSignIn(AddServer, "new")
        assertOpen(Users, SelectServer, SignIn("new"))
    }

    @Test
    fun `Back from signing in to the very first server leads to who is watching`() {
        navigator = opened(AddServer)
        navigator.openSignIn(AddServer, "home")
        assertOpen(Users, SignIn("home"))
    }

    private fun opened(screen: SignInDestination) = Navigator(mutableListOf(*initialEntries(screen)))
    private fun assertOpen(vararg screens: SignInDestination) = assertEquals(screens.toList(), navigator.entries.map { it.destination })
}
