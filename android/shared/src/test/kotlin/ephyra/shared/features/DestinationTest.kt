package ephyra.shared.features

import ephyra.core.Kind
import ephyra.shared.navigation.OpenScreens
import ephyra.shared.navigation.firstVisits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DestinationTest {
    private val open = OpenScreens(mutableListOf(*firstVisits(Destination.Home)))
    private val page get() = open.last as Destination.Details

    @Test
    fun `Back leaves a series and all of its episodes at once`() {
        open.openDetails(Destination.Home, "series")
        open.replaceInSeries(page, "one")
        open.replaceInSeries(page, "two")
        assertOpen(Destination.Home, Destination.Details("two"))

        open.close(page)
        assertOpen(Destination.Home)
    }

    @Test
    fun `pressing the episode or the title of the page itself changes nothing`() {
        open.openDetails(Destination.Home, "one")
        val before = open.list.toList()

        repeat(3) {
            open.replaceInSeries(page, "one")
            open.openDetails(page, "one")
        }

        assertEquals(before, open.list)
    }

    @Test
    fun `Back shows a title from its top, and the page it was chosen on where the user was`() {
        open.openTab(Destination.Home, Tab.Movies)
        val movies = visit()
        open.openDetails(open.last as Destination, "a")
        val a = visit()
        open.openDetails(page, "b")

        open.close(page)
        assertEquals("a", page.itemId)
        assertNotEquals(a, visit())

        open.close(page)
        assertEquals(movies, visit())
    }

    @Test
    fun `a page of the bar starts from its beginning, however often it was open`() {
        val home = visit()
        open.openTab(Destination.Home, Tab.Movies)
        val movies = visit()
        open.openDetails(open.last as Destination, "a")
        open.openTab(page, Tab.Movies)
        assertOpen(Destination.Home, Destination.Browse(Kind.MOVIE))
        assertNotEquals(movies, visit())

        open.openTab(open.last as Destination, Tab.Home)
        assertOpen(Destination.Home)
        assertNotEquals(home, visit())
    }

    @Test
    fun `two quick presses open one page`() {
        open.openDetails(Destination.Home, "a")
        open.openDetails(Destination.Home, "a")
        val movie = page
        open.openPlayer(movie, PlaybackRequest("a"))
        open.openPlayer(movie, PlaybackRequest("a"))
        open.openDetails(movie, "b")

        assertOpen(Destination.Home, movie, Destination.Player("a"))
    }

    private fun visit() = open.list.last().number
    private fun assertOpen(vararg screens: Destination) = assertEquals(screens.toList(), open.list.map { it.screen })
}
