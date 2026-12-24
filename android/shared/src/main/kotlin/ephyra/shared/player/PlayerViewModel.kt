package ephyra.shared.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Chapter
import ephyra.core.CoreException
import ephyra.core.Details
import ephyra.core.Intro
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.PlaybackConfig
import ephyra.core.PlaybackTracks
import ephyra.core.Query
import ephyra.shared.core.Session
import ephyra.shared.core.UiState
import ephyra.shared.core.asUiState
import ephyra.shared.details.episodes
import ephyra.shared.details.nextEpisode
import ephyra.shared.details.orElse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningReduce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

/** What plays. [next] is the episode after it */
data class NowPlaying(
    val item: Item,
    val version: MediaVersion,
    val chapters: List<Chapter> = emptyList(),
    val next: Item? = null,
    val ended: Boolean = false,
)

/** Plays one item for as long as its page is visible. Coming back to the page goes on from the same position */
class PlayerViewModel(
    private val session: Session,
    private val choice: Choice,
    private val video: VideoPlayer,
    private val previews: SeekPreviews,
) : ViewModel() {
    private val library = session.library
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val selected = MutableSharedFlow<PlaybackTracks>(extraBufferCapacity = 1)

    /** Where the page went away. Null means it did not yet */
    private var leftAt: ULong? = null

    val player = video.player
    val tracks = video.tracks
    val status = player.status().stateIn(viewModelScope, SharingStarted.WhileSubscribed(), PlayerStatus())
    val now = playing().asUiState(viewModelScope, again)

    /** Where the user seeks to. Null while they do not */
    private val mark = MutableStateFlow<Long?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val preview = now.mapNotNull { state -> state.value?.let { it.item.id to it.version } }
        .distinctUntilChanged()
        .flatMapLatest { (item, version) -> library.newest(version, of = item) }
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
        .map { UiState(it) }
        .catch { error -> if (error is CoreException) emit(UiState(error = error)) else throw error }
        .runningReduce { old, new -> UiState(new.value.orElse(old.value), new.error) }
        .onStart { season.value = null }

    fun chooseSeason(id: ItemId) {
        season.value = id
    }

    fun seekingTo(ms: Long?) {
        mark.value = ms
    }

    fun select(tracks: PlaybackTracks) {
        selected.tryEmit(tracks)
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

    private fun playing(): Flow<NowPlaying> = channelFlow {
        val details = details()
        val now = NowPlaying(details.item, version(details), details.chapters)
        send(now)

        val finding = launch { next(details.item)?.let { send(now.copy(next = it)) } }
        play(details.item)
        finding.cancel()
        send(now.copy(ended = true))
    }

    private suspend fun play(item: Item) {
        val config = PlaybackConfig(leftAt ?: choice.startMs, choice.version, tracks.value ?: choice.tracks)
        try {
            session.play(item.id, video, config, selected)
        } finally {
            if (tracks.value != null) leftAt = player.currentPosition.coerceAtLeast(0).toULong()
        }
    }

    /** A series plays the episode to go on with */
    private suspend fun details(): Details {
        val details = library.details(choice.item).first()
        if (details.item.kind != Kind.SERIES) return details

        val episode = library.nextEpisode(choice.item).first() ?: throw CoreException.Unplayable("a series without episodes")
        return library.details(episode.id).first()
    }

    private fun version(details: Details) = details.versions.find { it.id == choice.version }
        ?: details.versions.firstOrNull()
        ?: throw CoreException.Unplayable("${details.item.id} has no file")

    /** Without an answer there is only no button for it. A server older than Jellyfin 10.10 has none */
    private suspend fun intro(version: String): Intro? = try {
        library.intro(version)
    } catch (_: CoreException) {
        null
    }

    /** Without an answer there is only no button for it */
    private suspend fun next(item: Item): Item? = try {
        item.seriesId?.let { library.find(Query.EpisodesFrom(it, item.id), 2).first().getOrNull(1) }
    } catch (_: CoreException) {
        null
    }
}
