package ephyra.shared.features.player

import ephyra.core.MediaVersion
import ephyra.core.VideoPreviews
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeekPreviewStateTest {
    private val main = UnconfinedTestDispatcher()
    private val previews = VideoPreviews("s", "v1", 200u, 100u, 10u, 10u, 250u, 10.seconds.toJavaDuration())
    private val version = MutableStateFlow(MediaVersion("v1", "Coast", null, null, null, null, emptyList(), emptyList(), null, null, listOf(previews)))
    private val playback = CompletableDeferred<Duration>()
    private val downloaded = mutableListOf<Int>()
    private val loader = SeekPreviewLoader(targetWidth = 500, downloadSheet = { _, index -> downloaded += index }, loadSheet = { _, _ -> null })

    @Test
    fun `the pictures are downloaded once the film plays, the closest first`() = runTest(main) {
        open()
        assertEquals(emptyList<Int>(), downloaded)

        playback.complete(2100.seconds)

        assertEquals(listOf(2, 1, 0), downloaded)
    }

    @Test
    fun `a newer answer with the same file does not download them again`() = runTest(main) {
        open()
        playback.complete(Duration.ZERO)

        version.value = version.value.copy(defaultSubtitles = 3u)

        assertEquals(listOf(0, 1, 2), downloaded)
    }

    @Test
    fun `there is no preview after the user stops seeking`() = runTest(main) {
        val slow = SeekPreviewLoader(targetWidth = 500, downloadSheet = { _, _ -> }, loadSheet = { _, _ -> CompletableDeferred<Nothing>().await() })
        val state = open(slow)

        state.updatePosition(30.seconds)
        assertEquals("it still loads", SeekPreview(), state.preview.value)

        state.updatePosition(null)
        assertEquals(null, state.preview.value)
    }

    private fun TestScope.open(loader: SeekPreviewLoader = this@SeekPreviewStateTest.loader): SeekPreviewState {
        val state = SeekPreviewState(loader, version, backgroundScope, playback::await)
        backgroundScope.launch(main) { state.preview.collect {} }
        return state
    }
}
