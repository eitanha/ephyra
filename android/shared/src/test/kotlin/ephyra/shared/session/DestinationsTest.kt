package ephyra.shared.session

import ephyra.core.Kind
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.navigation.OpenScreens
import ephyra.shared.navigation.firstVisits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DestinationsTest {
    private val open = OpenScreens(mutableListOf(*firstVisits(Destination.Home)))
    private val page get() = open.last as Destination.Details

    @Test
    fun `Back leaves a series and all of its episodes at once`() {
        open.details(Destination.Home, "series")
        open.inSeries(page, "one")
        open.inSeries(page, "two")
        assertOpen(Destination.Home, Destination.Details("two"))

        open.close(page)
        assertOpen(Destination.Home)
    }

    @Test
    fun `pressing the episode or the title of the page itself changes nothing`() {
        open.details(Destination.Home, "one")
        val before = open.list.toList()

        repeat(3) {
            open.inSeries(page, "one")
            open.details(page, "one")
        }

        assertEquals(before, open.list)
    }

    @Test
    fun `Back shows a title from its top, and the page it was chosen on where the user was`() {
        open.goTo(Destination.Home, Tab.Movies)
        val movies = visit()
        open.details(open.last as Destination, "a")
        val a = visit()
        open.details(page, "b")

        open.close(page)
        assertEquals("a", page.item)
        assertNotEquals(a, visit())

        open.close(page)
        assertEquals(movies, visit())
    }

    @Test
    fun `a page of the bar starts from its beginning, however often it was open`() {
        val home = visit()
        open.goTo(Destination.Home, Tab.Movies)
        val movies = visit()
        open.details(open.last as Destination, "a")
        open.goTo(page, Tab.Movies)
        assertOpen(Destination.Home, Destination.Browse(Kind.MOVIE))
        assertNotEquals(movies, visit())

        open.goTo(open.last as Destination, Tab.Home)
        assertOpen(Destination.Home)
        assertNotEquals(home, visit())
    }

    @Test
    fun `two quick presses open one page`() {
        open.details(Destination.Home, "a")
        open.details(Destination.Home, "a")
        val movie = page
        open.play(movie, PlaybackRequest("a"))
        open.play(movie, PlaybackRequest("a"))
        open.details(movie, "b")

        assertOpen(Destination.Home, movie, Destination.Player("a"))
    }

    private fun visit() = open.list.last().number
    private fun assertOpen(vararg screens: Destination) = assertEquals(screens.toList(), open.list.map { it.screen })
}
