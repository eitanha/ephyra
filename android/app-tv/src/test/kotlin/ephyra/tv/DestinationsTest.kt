package ephyra.tv

import ephyra.core.Kind
import ephyra.shared.player.Choice
import ephyra.tv.components.Tab
import ephyra.tv.ui.OpenScreens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DestinationsTest {
    private val open = OpenScreens(mutableListOf(Destination.Home))
    private val page get() = open.last as Destination.Details

    @Test
    fun `Back leaves a series and all of its episodes at once`() {
        open.details(Destination.Home, "series")
        open.inSeries(page, "one")
        open.inSeries(page, "two")
        assertEquals(listOf("two"), items())

        open.close(page)
        assertEquals(listOf(Destination.Home), open.list)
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
    fun `a title that is opened again, or returned to, starts again`() {
        open.details(Destination.Home, "a")
        val first = page
        open.details(first, "b")
        open.details(page, "a")

        assertEquals(listOf("a", "b", "a"), items())
        assertEquals("none share their state", 4, (open.list + first).filterIsInstance<Destination.Details>().toSet().size)

        open.close(page)
        open.close(page)
        assertEquals("a", page.item)
        assertNotEquals(first, page)
    }

    @Test
    fun `two quick presses open one page`() {
        open.details(Destination.Home, "a")
        open.details(Destination.Home, "a")
        val movie = page
        open.play(movie, Choice("a"))
        open.play(movie, Choice("a"))
        open.details(movie, "b")

        assertEquals(listOf(Destination.Home, movie, Destination.Player("a")), open.list)
    }

    @Test
    fun `the pages of the bar lie on Home`() {
        open.details(Destination.Home, "a")
        val left = page
        open.goTo(left, Tab.Movies)
        open.goTo(left, Tab.Shows)

        assertEquals(listOf(Destination.Home, Destination.Browse(Kind.MOVIE)), open.list)
    }

    private fun items() = open.list.filterIsInstance<Destination.Details>().map { it.item }
}
