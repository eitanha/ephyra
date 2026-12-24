package ephyra.shared.navigation

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OpenScreensTest {
    private data class Screen(val name: String) : NavKey

    private val home = Screen("home")
    private val movies = Screen("movies")
    private val movie = Screen("movie")
    private val open = OpenScreens(mutableListOf(*firstVisits(home)))

    @Test
    fun `a screen that is opened again is a new visit`() {
        open.open(home, movie)
        val before = visit()
        open.close(movie)
        open.open(home, movie)
        assertNotEquals(before, visit())

        val replaced = visit()
        open.replace(movie, by = movies)
        open.replace(movies, by = movie)
        assertNotEquals(replaced, visit())
    }

    @Test
    fun `Back returns to the same visit`() {
        val before = visit()
        open.open(home, movie)
        open.close(movie)
        assertEquals(before, visit())
    }

    @Test
    fun `Back returns to a new visit of a screen that starts again`() {
        open.open(home, movies)
        val before = visit()
        open.open(movies, movie, startsAgain = true)
        open.close(movie)
        assertOpen(home, movies)
        assertNotEquals(before, visit())
    }

    @Test
    fun `the first one starts again only when it is what opens`() {
        val before = visit()
        open.open(home, movie)
        open.openOnFirst(movie, movies)
        assertOpen(home, movies)
        assertEquals(before, open.list.first().number)

        open.openOnFirst(movies, home)
        assertOpen(home)
        assertNotEquals(before, visit())
    }

    @Test
    fun `a second press on a screen that was left already does nothing`() {
        open.open(home, movies)
        open.open(home, movie)
        assertOpen(home, movies)

        open.open(movies, movie)
        open.close(movie)
        open.close(movie)
        open.replace(movie, by = home)
        assertOpen(home, movies)
    }

    @Test
    fun `opening what the user sees does nothing`() {
        open.open(home, movie)
        val before = open.list.toList()

        open.open(movie, movie, startsAgain = true)
        open.replace(movie, by = movie)
        open.openOnFirst(movie, movie)

        assertEquals(before, open.list)
    }

    @Test
    fun `the first one never closes`() {
        open.close(home)
        assertOpen(home)
    }

    @Test
    fun `returning to a screen closes what was opened after it, and it is the same visit`() {
        open.open(home, movies)
        val before = visit()
        open.open(movies, movie)
        open.open(movie, Screen("other"))
        open.returnTo(Screen("other"), movies)
        assertOpen(home, movies)
        assertEquals(before, visit())
    }

    @Test
    fun `returning to a screen that is not open puts it in the place of this one`() {
        open.open(home, movie)
        open.returnTo(movie, movies)
        assertOpen(home, movies)
    }

    private fun visit() = open.list.last().number
    private fun assertOpen(vararg screens: Screen) = assertEquals(screens.toList(), open.list.map { it.screen })
}
