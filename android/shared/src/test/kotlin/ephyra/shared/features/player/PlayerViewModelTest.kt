package ephyra.shared.features.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import ephyra.core.CoreLibrary
import ephyra.core.CoreLibraryInterface
import ephyra.core.CoreMarks
import ephyra.core.CoreSessionInterface
import ephyra.core.CoreTrackMemory
import ephyra.core.CoreTrackMemoryInterface
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.NoHandle
import ephyra.core.PlaybackConfig
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackSession
import ephyra.core.PlaybackStart
import ephyra.core.PlaybackStream
import ephyra.core.PlaybackTracks
import ephyra.core.PlayerBackend
import ephyra.core.PlayerCapabilities
import ephyra.core.PlayerEventSender
import ephyra.core.VideoPreviews
import ephyra.shared.core.FakeLibrary
import ephyra.shared.core.FakeTrackMemory
import ephyra.shared.core.Session
import ephyra.shared.core.details
import ephyra.shared.core.item
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.playback.VideoPlayer
import ephyra.shared.playback.subtitles.AssSubtitles
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val core = FakeLibrary()
    private val memory = FakeTrackMemory()

    @Before fun start() = Dispatchers.setMain(main)

    @After fun stop() = Dispatchers.resetMain()

    @Test
    fun `a track that the user chooses plays, and is remembered`() = runTest(main) {
        val storm = item("storm", Kind.EPISODE, of = item("harbor", Kind.SERIES))
        core.details[storm.id] = details(storm, listOf(file))
        val session = FakeSession(core, memory)
        val previews = SeekPreviewLoader(targetWidth = 500, downloadSheet = { _, _ -> }, loadSheet = { _, _ -> null })
        val viewModel = PlayerViewModel(Session(session, main), PlaybackRequest(storm.id), IdlePlayer(), previews, SavedStateHandle())
        backgroundScope.launch(main) { viewModel.nowPlaying.collect {} }
        val dutch = PlaybackSelection.Subtitles(4u)

        viewModel.select(dutch)

        assertEquals(listOf(dutch), session.selected)
        assertEquals(listOf(Triple(storm.id, "v1", dutch)), memory.choices)
        viewModel.viewModelScope.cancel()
    }

    private val file = MediaVersion("v1", "Storm", null, null, null, null, emptyList(), emptyList(), null, null, emptyList())
}

/** Its playbacks never end */
private class FakeSession(
    private val library: CoreLibraryInterface,
    private val memory: CoreTrackMemoryInterface,
) : CoreSessionInterface {
    val selected = mutableListOf<PlaybackSelection>()

    override fun library(): CoreLibrary = object : CoreLibrary(NoHandle), CoreLibraryInterface by library {}
    override fun marks() = CoreMarks(NoHandle)
    override fun trackMemory(): CoreTrackMemory = object : CoreTrackMemory(NoHandle), CoreTrackMemoryInterface by memory {}

    override fun play(itemId: ItemId, player: PlayerBackend, config: PlaybackConfig) = object : PlaybackSession(NoHandle) {
        override fun select(selection: PlaybackSelection) {
            selected += selection
        }

        override suspend fun waitUntilFinished() = awaitCancellation()
    }

    override suspend fun account() = error("not asked for")
    override suspend fun savedAccount() = error("not asked for")
    override suspend fun intro(versionId: String) = null
    override suspend fun previewSheet(previews: VideoPreviews, index: UInt) = error("not asked for")
}

/** Has nothing open */
private class IdlePlayer : VideoPlayer {
    override val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
        when (method.returnType) {
            Int::class.java -> Player.STATE_IDLE
            Long::class.java -> 0L
            Boolean::class.java -> false
            else -> null
        }
    } as Player
    override val assSubtitles: AssSubtitles get() = error("nothing is drawn")
    override val tracks = MutableStateFlow<PlaybackTracks?>(null)

    override fun capabilities(): PlayerCapabilities = error("not asked for")
    override fun load(stream: PlaybackStream, start: PlaybackStart, events: PlayerEventSender) = Unit
    override fun select(tracks: PlaybackTracks) = Unit
    override fun stop() = Unit
    override fun release() = Unit
}
