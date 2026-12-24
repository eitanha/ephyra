package ephyra.tv.ui

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenScreensTest {
    private data class Screen(val name: String) : NavKey

    private val home = Screen("home")
    private val movie = Screen("movie")
    private val player = Screen("player")
    private val open = OpenScreens(mutableListOf(home))

    @Test
    fun `a second press on a screen that was left already does nothing`() {
        open.open(home, movie)
        open.open(home, player)
        assertOpen(home, movie)

        open.open(movie, player)
        open.close(player)
        open.close(player)
        open.replace(player, by = home)
        assertOpen(home, movie)
    }

    @Test
    fun `no screen is open twice`() {
        open.open(home, movie)
        open.open(movie, movie)
        assertOpen(home, movie)

        open.open(movie, player)
        open.open(player, movie)
        assertOpen(home, movie)

        open.replace(movie, by = home)
        assertOpen(home)
    }

    @Test
    fun `the first one stays, whatever closes`() {
        open.close(home)
        assertOpen(home)

        open.open(home, movie)
        open.open(movie, player)
        open.goToFirst(player, to = movie)
        assertOpen(home, movie)
        open.goToFirst(movie, to = null)
        assertOpen(home)
    }

    @Test
    fun `replacing a screen closes others that go with it`() {
        open.open(home, movie)
        open.open(movie, player)

        open.replace(player, by = Screen("other"), with = { it == movie })

        assertOpen(home, Screen("other"))
    }

    private fun assertOpen(vararg screens: Screen) = assertEquals(screens.toList(), open.list)
}
