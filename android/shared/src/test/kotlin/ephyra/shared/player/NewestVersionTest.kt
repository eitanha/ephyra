package ephyra.shared.player

import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.VideoPreviews
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.Library
import ephyra.shared.core.details
import ephyra.shared.core.item
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NewestVersionTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()
    private val library = Library(core, main)

    private val coast = item("coast", Kind.MOVIE)
    private val old = MediaVersion("v1", "Coast", null, null, null, null, emptyList(), emptyList(), null, null, emptyList())
    private val new = old.copy(previews = listOf(VideoPreviews("s", "v1", 320u, 180u, 10u, 10u, 250u, 10_000u)))

    @Test
    fun `previews the server made after the answer was stored are found`() = runTest(main) {
        core.storedDetails[coast.id] = details(coast, listOf(old))
        core.details[coast.id] = details(coast, listOf(old.copy(id = "v0"), new))

        assertEquals(listOf(old, new), library.newest(old, of = coast.id).take(2).toList())
    }

    @Test
    fun `it stays as it is when the server does not answer`() = runTest(main) {
        assertEquals(old, library.newest(old, of = coast.id).first())
        assertEquals(listOf(old), library.newest(old, of = coast.id).toList())
    }
}
