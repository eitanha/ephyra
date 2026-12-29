package ephyra.shared.features.details

import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.core.Query
import ephyra.shared.core.Library
import ephyra.shared.features.NextEpisode
import ephyra.shared.features.SeasonEpisodes
import ephyra.shared.features.UiState
import ephyra.shared.features.catchErrors
import ephyra.shared.features.flatMapValue
import ephyra.shared.features.nextEpisode
import ephyra.shared.features.orElse
import ephyra.shared.features.seasonEpisodes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart

/** How many "More like this" has at most */
private const val MAX_SIMILAR = 20

/** What the user chose on the page, which it does not know from the server */
data class DetailsSelection(
    val seasonId: ItemId? = null,
    val versionId: String? = null,
    val audio: PlaybackSelection.Audio? = null,
    val subtitles: PlaybackSelection.Subtitles? = null,
) {
    fun with(selection: PlaybackSelection) = when (selection) {
        is PlaybackSelection.Audio -> copy(audio = selection)
        is PlaybackSelection.Subtitles -> copy(subtitles = selection)
    }

    /** Nothing is chosen any more of what [selection] is about */
    fun without(selection: PlaybackSelection) = when (selection) {
        is PlaybackSelection.Audio -> copy(audio = null)
        is PlaybackSelection.Subtitles -> copy(subtitles = null)
    }
}

/** Puts the page of one item together from the library. When a part of it fails, the rest stays, and so does every choice */
class DetailsLoader(private val library: Library, private val itemId: ItemId) {
    /** Also while nobody looks at the page, so coming back to it finds everything where it was */
    private var last: DetailsPage? = null

    fun page(selection: Flow<DetailsSelection>): Flow<UiState<DetailsPage>> = library.details(itemId).catchErrors()
        .flatMapValue { details -> page(details, selection.map { it.seasonId }.distinctUntilChanged()) }
        .onEach { new -> last = new.value?.orElse(last) ?: last }
        .combine(selection) { new, selected -> UiState(last?.run { copy(media = selectMedia(details, selected)) }, new.error) }

    private fun page(details: Details, selectedSeasonId: Flow<ItemId?>): Flow<UiState<DetailsPage>> {
        val item = details.item
        return when (item.kind) {
            Kind.MOVIE -> similar().map { UiState(DetailsPage(details, item, SeasonEpisodes.Empty, it)) }
            Kind.SERIES -> next().flatMapValue { series(details, it.item, selectedSeasonId) }
            Kind.EPISODE -> library.seasonEpisodes(item.seriesId, item, selectedSeasonId).map {
                UiState(DetailsPage(details, item, it.value, emptyList()), it.error)
            }
            Kind.SEASON, Kind.EXTRA -> flowOf(UiState(DetailsPage(details, item, SeasonEpisodes.Empty, emptyList())))
        }
    }

    private fun series(details: Details, playItem: Item?, selectedSeasonId: Flow<ItemId?>): Flow<UiState<DetailsPage>> =
        combine(library.seasonEpisodes(itemId, playItem, selectedSeasonId), similar()) { episodes, similar ->
            UiState(DetailsPage(details, playItem, episodes.value, similar), episodes.error)
        }

    /** Without an answer the page still has its seasons */
    private fun next() = library.nextEpisode(itemId).map { UiState(it.value ?: NextEpisode(null), it.error) }

    /** The page is as good without them, so it neither waits for them nor fails with them */
    private fun similar(): Flow<List<Item>?> = library.items(Query.Similar(itemId), MAX_SIMILAR).catchErrors()
        .map { if (it.error == null) it.value else it.value.orEmpty() }
        .onStart { emit(null) }
}

/** Nothing on the page goes away while something newer loads */
private fun DetailsPage.orElse(old: DetailsPage?) = copy(
    playItem = playItem ?: old?.playItem,
    episodes = episodes.orElse(old?.episodes),
    similar = similar ?: old?.similar,
)

private fun selectMedia(details: Details, selection: DetailsSelection): SelectedMedia? {
    val version = details.versions.find { it.id == selection.versionId } ?: details.versions.firstOrNull() ?: return null
    val audio = selection.audio?.v1 ?: version.defaultAudio ?: version.audio.firstOrNull()?.index
    val subtitles = if (selection.subtitles == null) version.defaultSubtitles else selection.subtitles.v1
    val tracks = PlaybackTracks(audio, subtitles)
    val hasChosen = selection.audio != null || selection.subtitles != null
    return SelectedMedia(version, tracks, chosenTracks = tracks.takeIf { hasChosen })
}
