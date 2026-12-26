package ephyra.shared.features.player

import ephyra.core.CoreException
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.details
import ephyra.shared.core.item
import ephyra.shared.features.PlaybackRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackItemLoaderTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()

    private val harbor = item("harbor", Kind.SERIES)
    private val storm = item("storm", Kind.EPISODE, of = harbor)
    private val coast = item("coast", Kind.MOVIE)

    @Test
    fun `a series plays the episode to go on with`() = runTest(main) {
        core.details += listOf(harbor, storm).associate { it.id to details(it, listOf(file("v1"))) }
        core.next.value = listOf(storm)

        assertEquals(storm, source(harbor).load(previousItemId = null).item)
    }

    @Test
    fun `a page that comes back goes on with what it played`() = runTest(main) {
        core.details += listOf(harbor, storm).associate { it.id to details(it, listOf(file("v1"))) }

        assertEquals(storm, source(harbor).load(previousItemId = storm.id).item)
    }

    @Test
    fun `a series without episodes and an item without a file cannot be played`() {
        core.details += listOf(harbor, coast).associate { it.id to details(it) }

        for (item in listOf(harbor, coast)) assertThrows(CoreException.Unplayable::class.java) {
            runTest(main) { source(item).run { updates(load(previousItemId = null)).first() } }
        }
    }

    @Test
    fun `a newer answer without files does not replace the stored one`() = runTest(main) {
        core.storedDetails[coast.id] = details(coast, listOf(file("v1")))
        core.details[coast.id] = details(coast)
        val files = follow(coast)
        assertEquals("v1", files.last())

        core.details[coast.id] = details(coast, listOf(file("v2")))
        core.version.value++

        assertEquals("v2", files.last())
    }

    /** The ids of the files that play, one after the other */
    private suspend fun TestScope.follow(item: Item): List<String> {
        val files = mutableListOf<String>()
        val source = source(item)
        val open = source.load(previousItemId = null)
        backgroundScope.launch(main) { source.updates(open).collect { files += it.version.id } }
        return files
    }

    private fun source(item: Item) = PlaybackItemLoader(Library(core, main), PlaybackRequest(item.id))
    private fun file(id: String) = MediaVersion(id, id, null, null, null, null, emptyList(), emptyList(), null, null, emptyList())
}
