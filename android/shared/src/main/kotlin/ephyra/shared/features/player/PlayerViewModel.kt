package ephyra.shared.features.player

import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.CoreException
import ephyra.core.Intro
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.PlaybackConfig
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.core.Log
import ephyra.shared.core.SelectedTrack
import ephyra.shared.core.Session
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.features.Retry
import ephyra.shared.features.asUiState
import ephyra.shared.playback.PlayerStatus
import ephyra.shared.playback.VideoPlayer
import ephyra.shared.playback.position
import ephyra.shared.playback.status
import kotlin.time.Duration
import kotlin.time.toJavaDuration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Plays one item for as long as its page is visible. Coming back to the page goes on from the same place */
class PlayerViewModel(
    private val session: Session,
    private val request: PlaybackRequest,
    private val video: VideoPlayer,
    previewLoader: SeekPreviewLoader,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val library = session.library
    private val itemLoader = PlaybackItemLoader(library, request)
    private val retry = Retry()
    private val selections = MutableSharedFlow<PlaybackSelection>(extraBufferCapacity = 1)

    val player = video.player
    val assSubtitles get() = video.assSubtitles
    val status = player.status().stateIn(viewModelScope, SharingStarted.WhileSubscribed(), PlayerStatus())

    /** Null until the film is open. It closes when the page goes away, and what the user does before it is open again would be lost */
    val tracks = combine(video.tracks, status) { tracks, status -> tracks.takeIf { status.isOpen } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    val nowPlaying = loadAndPlay().asUiState(viewModelScope, retry.requests)

    val seekPreview = SeekPreviewState(previewLoader, nowPlaying.mapNotNull { it.value?.version }, viewModelScope, ::awaitPlayback)
    val episodePicker = EpisodePickerState(library, nowPlaying.mapNotNull { it.value?.item })

    /** Only an episode has one. Null as well when the server has not marked it */
    @OptIn(ExperimentalCoroutinesApi::class)
    val intro = nowPlaying.mapNotNull { state -> state.value?.takeIf { it.item.kind == Kind.EPISODE }?.version?.id }
        .distinctUntilChanged()
        .mapLatest(::loadIntro)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    init {
        savedState.setSavedStateProvider(SNAPSHOT) { snapshot()?.toBundle() ?: Bundle() }
    }

    fun select(selection: PlaybackSelection) {
        selections.tryEmit(selection)
        nowPlaying.value.value?.let { rememberTrack(it, selection) }
    }

    /** For the whole series, when it is an episode. When that fails, the choice still holds for what plays now */
    private fun rememberTrack(playing: NowPlaying, selection: PlaybackSelection) {
        viewModelScope.launch {
            try {
                library.chooseTrack(SelectedTrack(playing.item, playing.version, selection))
            } catch (error: CoreException) {
                Log.warn("player", "cannot remember the track: $error")
            }
        }
    }

    fun retry() = retry.request()

    override fun onCleared() = video.release()

    /** Gives where the film is, once it plays */
    private suspend fun awaitPlayback(): Duration {
        status.first { !it.isBuffering }
        return player.position
    }

    private fun loadAndPlay(): Flow<NowPlaying> = flow {
        val snapshot = snapshot()
        val details = itemLoader.load(snapshot?.itemId)

        emitAll(itemLoader.updates(details).combine(play(details.item, snapshot)) { playing, hasEnded -> playing.copy(hasEnded = hasEnded) })
    }

    /** Whether it has ended. It goes on from the [snapshot], if there is one */
    private fun play(item: Item, snapshot: PlaybackSnapshot?): Flow<Boolean> = flow {
        val config = PlaybackConfig(
            start = (snapshot?.position ?: request.start)?.toJavaDuration(),
            paused = snapshot?.isPaused ?: false,
            versionId = request.versionId,
            selections = snapshot?.tracks?.toSelections() ?: request.selections,
        )
        emit(false)
        session.play(item.id, video, config, selections)
        emit(true)
    }

    /** Null until something was open. The player still knows it after it stopped, and otherwise it was another one */
    private fun snapshot(): PlaybackSnapshot? {
        val item = nowPlaying.value.value?.item
        val tracks = video.tracks.value
        if (item == null || tracks == null) return savedState.get<Bundle>(SNAPSHOT)?.let(PlaybackSnapshot::fromBundle)

        return PlaybackSnapshot(item.id, player.position, !player.playWhenReady, tracks)
    }

    /** Without an answer there is only no button for it. A server older than Jellyfin 10.10 has none */
    private suspend fun loadIntro(versionId: String): Intro? = try {
        library.intro(versionId)
    } catch (_: CoreException) {
        null
    }

    /** All of them, since what played goes on */
    private fun PlaybackTracks.toSelections() =
        listOfNotNull(audio?.let { PlaybackSelection.Audio(it) }, PlaybackSelection.Subtitles(subtitles))

    private companion object {
        const val SNAPSHOT = "snapshot"
    }
}
