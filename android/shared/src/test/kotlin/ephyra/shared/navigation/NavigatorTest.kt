package ephyra.shared.navigation

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NavigatorTest {
    private data class Screen(val name: String) : NavKey

    private val home = Screen("home")
    private val movies = Screen("movies")
    private val movie = Screen("movie")
    private val navigator = Navigator(mutableListOf(*initialEntries(home)))

    @Test
    fun `a screen that is opened again is a new visit`() {
        navigator.navigate(home, movie)
        val before = visit()
        navigator.goBack(movie)
        navigator.navigate(home, movie)
        assertNotEquals(before, visit())

        val replaced = visit()
        navigator.replace(movie, movies)
        navigator.replace(movies, movie)
        assertNotEquals(replaced, visit())
    }

    @Test
    fun `Back returns to the same visit`() {
        val before = visit()
        navigator.navigate(home, movie)
        navigator.goBack(movie)
        assertEquals(before, visit())
    }

    @Test
    fun `Back returns to a new visit of a screen that starts again`() {
        navigator.navigate(home, movies)
        val before = visit()
        navigator.navigate(movies, movie, shouldResetFrom = true)
        navigator.goBack(movie)
        assertOpen(home, movies)
        assertNotEquals(before, visit())
    }

    @Test
    fun `the first one starts again only when it is what opens`() {
        val before = visit()
        navigator.navigate(home, movie)
        navigator.navigateFromRoot(movie, movies)
        assertOpen(home, movies)
        assertEquals(before, navigator.entries.first().id)

        navigator.navigateFromRoot(movies, home)
        assertOpen(home)
        assertNotEquals(before, visit())
    }

    @Test
    fun `a second press on a screen that was left already does nothing`() {
        navigator.navigate(home, movies)
        navigator.navigate(home, movie)
        assertOpen(home, movies)

        navigator.navigate(movies, movie)
        navigator.goBack(movie)
        navigator.goBack(movie)
        navigator.replace(movie, home)
        assertOpen(home, movies)
    }

    @Test
    fun `opening what the user sees does nothing`() {
        navigator.navigate(home, movie)
        val before = navigator.entries.toList()

        navigator.navigate(movie, movie, shouldResetFrom = true)
        navigator.replace(movie, movie)
        navigator.navigateFromRoot(movie, movie)

        assertEquals(before, navigator.entries)
    }

    @Test
    fun `the first one never closes`() {
        navigator.goBack(home)
        assertOpen(home)
    }

    @Test
    fun `returning to a screen closes what was opened after it, and it is the same visit`() {
        navigator.navigate(home, movies)
        val before = visit()
        navigator.navigate(movies, movie)
        navigator.navigate(movie, Screen("other"))
        navigator.popTo(Screen("other"), movies)
        assertOpen(home, movies)
        assertEquals(before, visit())
    }

    @Test
    fun `returning to a screen that is not open puts it in the place of this one`() {
        navigator.navigate(home, movie)
        navigator.popTo(movie, movies)
        assertOpen(home, movies)
    }

    private fun visit() = navigator.entries.last().id
    private fun assertOpen(vararg screens: Screen) = assertEquals(screens.toList(), navigator.entries.map { it.destination })
}
