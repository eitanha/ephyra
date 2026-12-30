package ephyra.shared.features

import ephyra.core.Kind
import ephyra.core.PlaybackSelection
import ephyra.shared.navigation.Navigator
import ephyra.shared.navigation.initialEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DestinationTest {
    private val navigator = Navigator(mutableListOf(*initialEntries(Destination.Home)))
    private val page get() = navigator.current as Destination.Details

    @Test
    fun `Back leaves a series and all of its episodes at once`() {
        navigator.openDetails(Destination.Home, "series")
        navigator.replaceInSeries(page, "one")
        navigator.replaceInSeries(page, "two")
        assertOpen(Destination.Home, Destination.Details("two"))

        navigator.goBack(page)
        assertOpen(Destination.Home)
    }

    @Test
    fun `pressing the episode or the title of the page itself changes nothing`() {
        navigator.openDetails(Destination.Home, "one")
        val before = navigator.entries.toList()

        repeat(3) {
            navigator.replaceInSeries(page, "one")
            navigator.openDetails(page, "one")
        }

        assertEquals(before, navigator.entries)
    }

    @Test
    fun `Back shows a title from its top, and the page it was chosen on where the user was`() {
        navigator.openTab(Destination.Home, Tab.Movies)
        val movies = visit()
        navigator.openDetails(navigator.current as Destination, "a")
        val a = visit()
        navigator.openDetails(page, "b")

        navigator.goBack(page)
        assertEquals("a", page.itemId)
        assertNotEquals(a, visit())

        navigator.goBack(page)
        assertEquals(movies, visit())
    }

    @Test
    fun `a page of the bar starts from its beginning, however often it was open`() {
        val home = visit()
        navigator.openTab(Destination.Home, Tab.Movies)
        val movies = visit()
        navigator.openDetails(navigator.current as Destination, "a")
        navigator.openTab(page, Tab.Movies)
        assertOpen(Destination.Home, Destination.Browse(Kind.MOVIE))
        assertNotEquals(movies, visit())

        navigator.openTab(navigator.current as Destination, Tab.Home)
        assertOpen(Destination.Home)
        assertNotEquals(home, visit())
    }

    @Test
    fun `two quick presses open one page`() {
        navigator.openDetails(Destination.Home, "a")
        navigator.openDetails(Destination.Home, "a")
        val movie = page
        navigator.openPlayer(movie, PlaybackRequest("a"))
        navigator.openPlayer(movie, PlaybackRequest("a"))
        navigator.openDetails(movie, "b")

        assertOpen(Destination.Home, movie, Destination.Player("a"))
    }

    @Test
    fun `the player gets only the tracks that the user chose, and off is one of them`() {
        val audio = PlaybackSelection.Audio(2u)
        val off = PlaybackSelection.Subtitles(null)

        for (selections in listOf(emptyList(), listOf(audio), listOf(off), listOf(audio, PlaybackSelection.Subtitles(3u)))) {
            val request = PlaybackRequest("a", selections = selections)
            assertEquals(request, request.toDestination().toPlaybackRequest())
        }
    }

    @Test
    fun `what an older version of the app saved keeps the subtitles off`() {
        val player = Destination.Player("a", tracks = SelectedTracks(audio = 1, subtitles = null))

        assertEquals(listOf(PlaybackSelection.Audio(1u), PlaybackSelection.Subtitles(null)), player.toPlaybackRequest().selections)
    }

    private fun visit() = navigator.entries.last().id
    private fun assertOpen(vararg screens: Destination) = assertEquals(screens.toList(), navigator.entries.map { it.destination })
}
