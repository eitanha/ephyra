package ephyra.shared.details

import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.core.Query
import ephyra.shared.core.Library
import ephyra.shared.core.UiState
import ephyra.shared.core.orError
import ephyra.shared.core.withParts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart

/** How many "More like this" has at most */
private const val SIMILAR = 20

/** What the user chose on the page, which it does not know from the server */
data class Choices(
    val season: ItemId? = null,
    val version: String? = null,
    val audio: PlaybackSelection.Audio? = null,
    val subtitles: PlaybackSelection.Subtitles? = null,
)

/** Puts the page of one item together from the library. When a part of it fails, the rest stays, and so does every choice */
class DetailsSource(private val library: Library, private val id: ItemId) {
    /** Also while nobody looks at the page, so coming back to it finds everything where it was */
    private var last: DetailsPage? = null

    fun page(choices: Flow<Choices>): Flow<UiState<DetailsPage>> = library.details(id).orError()
        .withParts { details -> page(details, choices.map { it.season }.distinctUntilChanged()) }
        .onEach { new -> last = new.value?.orElse(last) ?: last }
        .combine(choices) { new, chosen -> UiState(last?.run { copy(file = file(details, chosen)) }, new.error) }

    private fun page(details: Details, season: Flow<ItemId?>): Flow<UiState<DetailsPage>> {
        val item = details.item
        return when (item.kind) {
            Kind.MOVIE -> similar().map { UiState(DetailsPage(details, item, Episodes.None, it)) }
            Kind.SERIES -> next().withParts { series(details, it.item, season) }
            Kind.EPISODE -> library.episodes(item.seriesId, item, season).map {
                UiState(DetailsPage(details, item, it.value, emptyList()), it.error)
            }
            Kind.SEASON, Kind.EXTRA -> flowOf(UiState(DetailsPage(details, item, Episodes.None, emptyList())))
        }
    }

    private fun series(details: Details, play: Item?, season: Flow<ItemId?>): Flow<UiState<DetailsPage>> =
        combine(library.episodes(id, play, season), similar()) { episodes, similar ->
            UiState(DetailsPage(details, play, episodes.value, similar), episodes.error)
        }

    /** Without an answer the page still has its seasons */
    private fun next() = library.nextEpisode(id).map { UiState(it.value ?: NextEpisode(null), it.error) }

    /** The page is as good without them, so it neither waits for them nor fails with them */
    private fun similar(): Flow<List<Item>?> = library.find(Query.Similar(id), SIMILAR).orError()
        .map { if (it.error == null) it.value else it.value.orEmpty() }
        .onStart { emit(null) }
}

/** Nothing on the page goes away while something newer loads */
private fun DetailsPage.orElse(old: DetailsPage?) = copy(
    play = play ?: old?.play,
    episodes = episodes.orElse(old?.episodes),
    similar = similar ?: old?.similar,
)

private fun file(details: Details, chosen: Choices): ChosenFile? {
    val version = details.versions.find { it.id == chosen.version } ?: details.versions.firstOrNull() ?: return null
    val audio = chosen.audio?.v1 ?: version.defaultAudio ?: version.audio.firstOrNull()?.index
    val subtitles = if (chosen.subtitles == null) version.defaultSubtitles else chosen.subtitles.v1
    return ChosenFile(version, PlaybackTracks(audio, subtitles))
}
