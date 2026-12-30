package ephyra.shared.features.player

import ephyra.core.CoreException
import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.Query
import ephyra.shared.core.Library
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.features.nextEpisode
import ephyra.shared.features.toUiStates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart

/** Finds what to play in the library */
class PlaybackItemLoader(private val library: Library, private val request: PlaybackRequest) {
    /** What to play. [previousItemId] is what the page played before it went away. A series plays the episode to go on with */
    suspend fun load(previousItemId: ItemId?): Details {
        val details = library.details(previousItemId ?: request.itemId).first().getOrThrow()
        if (details.item.kind != Kind.SERIES) return details

        val next = library.withoutCache().nextEpisode(details.item.id).first()
        next.error?.let { throw it }
        val episode = next.value?.item ?: throw CoreException.Unplayable("a series without episodes")
        return library.details(episode.id).first().getOrThrow()
    }

    /** What was [loaded], and then each time the library knows more about it */
    fun updates(loaded: Details): Flow<NowPlaying> = combine(latestDetails(loaded), neighbors(loaded.item)) { details, neighbors ->
        NowPlaying(details.item, selectVersion(details), details.chapters, neighbors.previous, neighbors.next)
    }

    /** What is stored can be from before the server made its previews, or got another file. Without an answer it stays as it is */
    private fun latestDetails(loaded: Details): Flow<Details> = library.details(loaded.item.id).toUiStates()
        .mapNotNull { state -> state.value?.takeIf { it.versions.isNotEmpty() } }
        .onStart { emit(loaded) }

    private fun selectVersion(details: Details) = details.versions.find { it.id == request.versionId }
        ?: details.versions.firstOrNull()
        ?: throw CoreException.Unplayable("${details.item.id} has no file")

    /** Playing does not wait for them. Without an answer there are only no buttons for them */
    private fun neighbors(item: Item): Flow<Neighbors> {
        val seriesId = item.seriesId ?: return flowOf(Neighbors())
        return library.items(Query.EpisodesAround(seriesId, item.id), 3).toUiStates()
            .map { it.value.orEmpty().neighbors(item) }
            .onStart { emit(Neighbors()) }
    }

    private fun List<Item>.neighbors(item: Item): Neighbors {
        val index = indexOfFirst { it.id == item.id }
        return if (index < 0) Neighbors() else Neighbors(getOrNull(index - 1), getOrNull(index + 1))
    }

    private class Neighbors(val previous: Item? = null, val next: Item? = null)
}
