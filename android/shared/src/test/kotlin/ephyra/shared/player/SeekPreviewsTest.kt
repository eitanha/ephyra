package ephyra.shared.player

import coil3.ColorImage
import coil3.Image
import ephyra.core.MediaVersion
import ephyra.core.VideoPreviews
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeekPreviewsTest {
    private val sheets = List(3) { ColorImage(width = 1000, height = 600) }
    private val answers = List(3) { CompletableDeferred<Image?>() }
    private val loaded = mutableListOf<Pair<Int, Int>>()
    private val mark = MutableStateFlow<Long?>(null)
    private val shown = mutableListOf<Preview?>()

    /** 10 in a line, 10 lines on a sheet, one for every 10 seconds */
    private val small = VideoPreviews("s", "v1", 200u, 100u, 10u, 10u, 250u, 10_000u)

    private val previews = SeekPreviews(drawnWidth = 500) { of, number ->
        loaded += of.width.toInt() to number
        answers[number].await()
    }

    @Test
    fun `the picture is cut from the sheet at the moment, also when the sheet was loaded smaller`() = runTest {
        follow(small)
        answers[0].complete(sheets[0])

        mark.value = 125_000

        assertEquals(Preview(Preview.Part(sheets[0], left = 200, top = 50, width = 100, height = 50)), shown.last())
        assertEquals(listOf(200 to 0), loaded)
    }

    @Test
    fun `the last picture stays until the next sheet is there, which is loaded once while the mark moves on`() = runTest {
        follow(small)
        mark.value = 990_000
        assertEquals("it still loads", Preview(), shown.last())
        answers[0].complete(sheets[0])
        val last = shown.last()

        mark.value = 1_000_000
        mark.value = 1_010_000
        assertEquals(last, shown.last())
        answers[1].complete(sheets[1])

        assertEquals(Preview(Preview.Part(sheets[1], left = 100, top = 0, width = 100, height = 50)), shown.last())
        assertEquals(listOf(200 to 0, 200 to 1), loaded)
    }

    @Test
    fun `there is none without a sheet, or when the user stops seeking`() = runTest {
        follow(small)
        mark.value = 0
        answers[0].complete(null)
        assertEquals(null, shown.last())

        mark.value = 1_000_000
        answers[1].complete(sheets[1])
        mark.value = null
        assertEquals(null, shown.last())
    }

    @Test
    fun `after the last picture it stays at that one`() = runTest {
        follow(small)
        answers[2].complete(sheets[2])

        mark.value = 9_000_000

        assertEquals(Preview(Preview.Part(sheets[2], left = 900, top = 200, width = 100, height = 50)), shown.last())
    }

    @Test
    fun `it takes the sharpest that is not wider than it is drawn`() = runTest {
        follow(small, small.copy(width = 400u, height = 200u), small.copy(width = 800u, height = 400u))

        mark.value = 0

        assertEquals(listOf(400 to 0), loaded)
        assertEquals(null, previews.of(version(), mark).first())
    }

    private fun TestScope.follow(vararg of: VideoPreviews) = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        previews.of(version(*of), mark).toList(shown)
    }

    private fun version(vararg previews: VideoPreviews) =
        MediaVersion("v1", "Coast", null, null, null, null, emptyList(), emptyList(), null, null, previews.toList())
}
