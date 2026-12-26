package ephyra.shared.features.player

import coil3.ColorImage
import coil3.Image
import ephyra.core.MediaVersion
import ephyra.core.VideoPreviews
import ephyra.shared.images.ImageSheet
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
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
class SeekPreviewLoaderTest {
    /** Says where it was cut out */
    private data class Cut(val sheet: Int, val left: Int, val top: Int, val w: Int, val h: Int) : Image by ColorImage()

    private val sheets = List(3) { number -> ImageSheet { left, top, width, height -> Cut(number, left, top, width, height) } }
    private val answers = List(3) { CompletableDeferred<ImageSheet?>() }
    private val loaded = mutableListOf<Pair<Int, Int>>()
    private val stored = mutableListOf<Int>()
    private val mark = MutableStateFlow<Duration?>(null)
    private val shown = mutableListOf<SeekPreview?>()

    /** 10 in a line, 10 lines on a sheet, one for every 10 seconds */
    private val small = VideoPreviews("s", "v1", 200u, 100u, 10u, 10u, 250u, 10.seconds.toJavaDuration())

    private val previews = SeekPreviewLoader(
        targetWidth = 500,
        downloadSheet = { _, number -> stored += number },
        loadSheet = { preview, number ->
            loaded += preview.width.toInt() to number
            answers[number].await()
        },
    )

    @Test
    fun `the picture is cut from the sheet at the moment`() = runTest {
        follow(small)
        answers[0].complete(sheets[0])

        mark.value = 125.seconds

        assertEquals(SeekPreview(Cut(sheet = 0, left = 400, top = 100, w = 200, h = 100)), shown.last())
    }

    @Test
    fun `the last picture stays until the next sheet is there, which is opened once while the mark moves on`() = runTest {
        follow(small)
        mark.value = 990.seconds
        assertEquals("it still loads", SeekPreview(), shown.last())
        answers[0].complete(sheets[0])
        val last = shown.last()

        mark.value = 1000.seconds
        mark.value = 1010.seconds
        assertEquals(last, shown.last())
        answers[1].complete(sheets[1])

        assertEquals(SeekPreview(Cut(sheet = 1, left = 200, top = 0, w = 200, h = 100)), shown.last())
        assertEquals(listOf(200 to 0, 200 to 1), loaded)
    }

    @Test
    fun `there is none without a sheet, or as soon as the user stops seeking`() = runTest {
        follow(small)
        mark.value = Duration.ZERO
        answers[0].complete(null)
        assertEquals(null, shown.last())

        mark.value = 1000.seconds
        mark.value = null
        answers[1].complete(sheets[1])
        assertEquals(null, shown.last())
    }

    @Test
    fun `after the last picture it stays at that one`() = runTest {
        follow(small)
        answers[2].complete(sheets[2])

        mark.value = 9000.seconds

        assertEquals(SeekPreview(Cut(sheet = 2, left = 1800, top = 400, w = 200, h = 100)), shown.last())
    }

    @Test
    fun `all sheets are stored while the film plays, the closest first`() = runTest {
        previews.downloadSheets(version(small), position = 2100.seconds)

        assertEquals(listOf(2, 1, 0), stored)
    }

    @Test
    fun `it takes the sharpest that is not wider than it is drawn`() = runTest {
        follow(small, small.copy(width = 400u, height = 200u), small.copy(width = 800u, height = 400u))

        mark.value = Duration.ZERO

        assertEquals(listOf(400 to 0), loaded)
        assertEquals(null, previews.preview(version(), mark).first())
    }

    private fun TestScope.follow(vararg of: VideoPreviews) = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        previews.preview(version(*of), mark).toList(shown)
    }

    private fun version(vararg previews: VideoPreviews) =
        MediaVersion("v1", "Coast", null, null, null, null, emptyList(), emptyList(), null, null, previews.toList())
}
