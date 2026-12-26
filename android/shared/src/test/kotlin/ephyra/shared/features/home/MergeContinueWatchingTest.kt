package ephyra.shared.features.home

import ephyra.core.Item
import ephyra.core.Kind
import ephyra.shared.core.item
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeContinueWatchingTest {
    private val harbor = item("harbor", Kind.SERIES)
    private val winter = item("winter", Kind.SERIES)
    private val coast = item("coast", Kind.MOVIE)
    private val harbor1 = episode(1, harbor)
    private val harbor2 = episode(2, harbor)
    private val harbor3 = episode(3, harbor)
    private val winter2 = episode(2, winter)

    @Test
    fun `what was watched last comes first, whether it was started or is next`() {
        val history = listOf(episode(1, winter), coast, harbor2)

        assertEquals(listOf(winter2, coast, harbor2), mergeContinueWatching(listOf(harbor2, coast), listOf(winter2), history))
    }

    @Test
    fun `a series is there once, with the episode that was started`() {
        assertEquals(listOf(harbor2), mergeContinueWatching(listOf(harbor2), listOf(harbor2), listOf(harbor2, harbor1)))
    }

    @Test
    fun `an episode left halfway makes way for the next one once a later one was watched`() {
        assertEquals(listOf(harbor3), mergeContinueWatching(listOf(harbor1), listOf(harbor3), listOf(harbor2, harbor1)))
    }

    @Test
    fun `what was watched to its end is not there`() {
        assertEquals(emptyList<Item>(), mergeContinueWatching(emptyList(), emptyList(), listOf(coast, harbor1)))
    }

    @Test
    fun `what the history does not reach comes last`() {
        assertEquals(listOf(coast, harbor2, winter2), mergeContinueWatching(listOf(harbor2, coast), listOf(winter2), listOf(coast)))
    }

    private fun episode(number: Int, of: Item) = item("${of.id} $number", Kind.EPISODE, of = of)
}
