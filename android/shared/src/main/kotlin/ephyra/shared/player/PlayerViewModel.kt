package ephyra.shared.player

import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Chapter
import ephyra.core.CoreException
import ephyra.core.Intro
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.PlaybackConfig
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.core.Session
import ephyra.shared.core.UiState
import ephyra.shared.core.asUiState
import ephyra.shared.details.episodes
import ephyra.shared.details.orElse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningReduce
import kotlinx.coroutines.flow.stateIn

/**
 * What the user wants to play. Without a [version] or [tracks], the core takes the ones of their account, and without
 * [startMs] it goes on where they stopped
 */
data class Choice(
    val item: ItemId,
    val version: String? = null,
    val tracks: PlaybackTracks? = null,
    val startMs: ULong? = null,
)

/** What plays, the file of it, and the episodes before and after it */
data class NowPlaying(
    val item: Item,
    val version: MediaVersion,
    val chapters: List<Chapter>,
    val previous: Item?,
    val next: Item?,
    val ended: Boolean = false,
)

/** Plays one item for as long as its page is visible. Coming back to the page goes on from the same place */
class PlayerViewModel(
    private val session: Session,
    private val choice: Choice,
    private val video: VideoPlayer,
    private val previews: SeekPreviews,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val library = session.library
    private val source = PlayerSource(library, choice)
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val selected = MutableSharedFlow<PlaybackSelection>(extraBufferCapacity = 1)

    val player = video.player
    val styled = video.styled
    val status = player.status().stateIn(viewModelScope, SharingStarted.WhileSubscribed(), PlayerStatus())

    /** Null until the film is open. It closes when the page goes away, and what the user does before it is open again would be lost */
    val tracks = combine(video.tracks, status) { tracks, status -> tracks.takeIf { status.open } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    val now = playing().asUiState(viewModelScope, again)

    /** Where the user seeks to. Null while they do not */
    private val mark = MutableStateFlow<Long?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val preview = now.mapNotNull { it.value?.version }
        .distinctUntilChanged()
        .flatMapLatest { merge(previews.of(it, mark), preparing(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** Only an episode has one. Null as well when the server has not marked it */
    @OptIn(ExperimentalCoroutinesApi::class)
    val intro = now.mapNotNull { state -> state.value?.takeIf { it.item.kind == Kind.EPISODE }?.version?.id }
        .distinctUntilChanged()
        .mapLatest(::intro)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** The season the user looks at. Null means the one that plays */
    private val season = MutableStateFlow<ItemId?>(null)

    /** The seasons of the series that plays. Each time the page collects them, they start anew at what plays */
    @OptIn(ExperimentalCoroutinesApi::class)
    val episodes = now.mapNotNull { it.value?.item }
        .distinctUntilChangedBy { it.id }
        .flatMapLatest { library.episodes(it.seriesId, it, season) }
        .runningReduce { old, new -> UiState(new.value.orElse(old.value), new.error) }
        .onStart { season.value = null }

    init {
        saved.setSavedStateProvider(LEFT_AT) { leftAt()?.toBundle() ?: Bundle() }
    }

    fun chooseSeason(id: ItemId) {
        season.value = id
    }

    fun seekingTo(ms: Long?) {
        mark.value = ms
    }

    fun select(selection: PlaybackSelection) {
        selected.tryEmit(selection)
    }

    fun tryAgain() {
        again.tryEmit(Unit)
    }

    override fun onCleared() = video.release()

    /** Waits until the film plays, so that it does not start later */
    private fun preparing(version: MediaVersion): Flow<Nothing> = flow {
        status.first { !it.waiting }
        previews.prepare(version, player.currentPosition)
    }

    private fun playing(): Flow<NowPlaying> = flow {
        val left = leftAt()
        val open = source.open(left?.item)

        emitAll(source.follow(open).combine(play(open.item, left)) { now, ended -> now.copy(ended = ended) })
    }

    /** Whether it has ended. It goes on from where the page was [left], if it was */
    private fun play(item: Item, left: LeftAt?): Flow<Boolean> = flow {
        val config = PlaybackConfig(
            startMs = left?.positionMs ?: choice.startMs,
            paused = left?.paused ?: false,
            versionId = choice.version,
            tracks = left?.tracks ?: choice.tracks,
        )
        emit(false)
        session.play(item.id, video, config, selected)
        emit(true)
    }

    /** Null until something was open. The player still knows it after it stopped, and otherwise it was another one */
    private fun leftAt(): LeftAt? {
        val item = now.value.value?.item
        val open = video.tracks.value
        if (item == null || open == null) return saved.get<Bundle>(LEFT_AT)?.let(LeftAt::of)

        return LeftAt(item.id, player.currentPosition.coerceAtLeast(0).toULong(), !player.playWhenReady, open)
    }

    /** Without an answer there is only no button for it. A server older than Jellyfin 10.10 has none */
    private suspend fun intro(version: String): Intro? = try {
        library.intro(version)
    } catch (_: CoreException) {
        null
    }

    private companion object {
        const val LEFT_AT = "left at"
    }
}
