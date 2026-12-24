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
    private val stored = mutableListOf<Int>()
    private val mark = MutableStateFlow<Long?>(null)
    private val shown = mutableListOf<Preview?>()

    /** 10 in a line, 10 lines on a sheet, one for every 10 seconds */
    private val small = VideoPreviews("s", "v1", 200u, 100u, 10u, 10u, 250u, 10_000u)

    private val previews = SeekPreviews(
        drawnWidth = 500,
        download = { _, number -> stored += number },
        load = { of, number ->
            loaded += of.width.toInt() to number
            answers[number].await()
        },
    )

    @Test
    fun `the picture is cut from the sheet at the moment, also when the sheet was loaded smaller`() = runTest {
        follow(small)
        answers[0].complete(sheets[0])

        mark.value = 125_000

        assertEquals(Preview(Preview.Part(sheets[0], left = 200, top = 50, width = 100, height = 50)), shown.last())
    }

    @Test
    fun `the sheets beside the one at the mark are loaded next, and no others`() = runTest {
        follow(small)
        answers.forEach { it.complete(null) }

        mark.value = 1_000_000
        assertEquals(listOf(1, 2, 0), loaded.map { it.second })

        loaded.clear()
        mark.value = 2_000_000
        assertEquals("there are only three", listOf(2, 1), loaded.map { it.second })
    }

    @Test
    fun `while the film plays, the sheet of its position is loaded, and all are stored`() = runTest {
        answers.forEach { it.complete(null) }
        val position = MutableStateFlow(1_200_000L)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { previews.prepare(version(small), position) }

        assertEquals(1, loaded.first().second)
        assertEquals(listOf(0, 1, 2), stored)

        position.value = 2_000_000
        assertEquals(2, loaded.last().second)
    }

    @Test
    fun `the last picture stays until the next sheet is there, which goes on loading while the mark moves on`() = runTest {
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
        assertEquals("each once for the mark and once as a neighbour", listOf(0, 1, 1, 2), loaded.map { it.second })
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
