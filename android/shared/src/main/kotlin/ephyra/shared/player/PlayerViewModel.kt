package ephyra.shared.player

import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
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
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.core.Query
import ephyra.shared.core.Session
import ephyra.shared.core.UiState
import ephyra.shared.core.asUiState
import ephyra.shared.core.orError
import ephyra.shared.details.episodes
import ephyra.shared.details.nextEpisode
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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

/** What plays. [next] is the episode after it */
data class NowPlaying(
    val item: Item,
    val version: MediaVersion,
    val chapters: List<Chapter>,
    val next: Item?,
    val ended: Boolean,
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
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val selected = MutableSharedFlow<PlaybackSelection>(extraBufferCapacity = 1)

    val player = video.player
    val tracks = video.tracks
    val status = player.status().stateIn(viewModelScope, SharingStarted.WhileSubscribed(), PlayerStatus())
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
        saved.setSavedStateProvider(PLACE) { place()?.toBundle() ?: Bundle() }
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
        val place = place()
        val first = details(place)
        val item = first.item

        emitAll(combine(newest(first), next(item), play(item, place)) { details, next, ended ->
            NowPlaying(details.item, version(details), details.chapters, next, ended)
        })
    }

    /** Whether it has ended. It goes on from the [place] where the page went away, if it did */
    private fun play(item: Item, place: Place?): Flow<Boolean> = flow {
        val config = PlaybackConfig(
            startMs = place?.positionMs ?: choice.startMs,
            paused = place?.paused ?: false,
            version = choice.version,
            tracks = place?.tracks ?: choice.tracks,
        )
        emit(false)
        session.play(item.id, video, config, selected)
        emit(true)
    }

    /** Null until something was open. The player still knows it after it stopped, and otherwise it was another one */
    private fun place(): Place? {
        val item = now.value.value?.item
        val open = video.tracks.value
        if (item == null || open == null) return saved.get<Bundle>(PLACE)?.let(Place::of)

        return Place(item.id, player.currentPosition.coerceAtLeast(0).toULong(), !player.playWhenReady, open)
    }

    /** A series plays the episode to go on with */
    private suspend fun details(place: Place?): Details {
        val details = library.details(place?.item ?: choice.item).first()
        if (details.item.kind != Kind.SERIES) return details

        val next = library.fresh().nextEpisode(details.item.id).first()
        next.error?.let { throw it }
        val episode = next.value?.item ?: throw CoreException.Unplayable("a series without episodes")
        return library.details(episode.id).first()
    }

    /** What is stored can be from before the server made its previews, or got another file. Without an answer it stays as it is */
    private fun newest(details: Details): Flow<Details> = library.details(details.item.id).orError()
        .mapNotNull { state -> state.value?.takeIf { it.versions.isNotEmpty() } }
        .onStart { emit(details) }

    private fun version(details: Details) = details.versions.find { it.id == choice.version }
        ?: details.versions.firstOrNull()
        ?: throw CoreException.Unplayable("${details.item.id} has no file")

    /** Playing does not wait for it. Without an answer there is only no button for it */
    private fun next(item: Item): Flow<Item?> {
        val series = item.seriesId ?: return flowOf(null)
        return library.find(Query.EpisodesFrom(series, item.id), 2).orError()
            .map { it.value?.getOrNull(1) }
            .onStart { emit(null) }
    }

    /** Without an answer there is only no button for it. A server older than Jellyfin 10.10 has none */
    private suspend fun intro(version: String): Intro? = try {
        library.intro(version)
    } catch (_: CoreException) {
        null
    }

    private companion object {
        const val PLACE = "place"
    }
}
