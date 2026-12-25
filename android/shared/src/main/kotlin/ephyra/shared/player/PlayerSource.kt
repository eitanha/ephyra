package ephyra.shared.player

import ephyra.core.CoreException
import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.Query
import ephyra.shared.core.Library
import ephyra.shared.core.orError
import ephyra.shared.details.nextEpisode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart

/** Finds what to play in the library */
class PlayerSource(private val library: Library, private val choice: Choice) {
    /** What to open. [before] is what the page played before it went away. A series plays the episode to go on with */
    suspend fun open(before: ItemId?): Details {
        val details = library.details(before ?: choice.item).first()
        if (details.item.kind != Kind.SERIES) return details

        val next = library.fresh().nextEpisode(details.item.id).first()
        next.error?.let { throw it }
        val episode = next.value?.item ?: throw CoreException.Unplayable("a series without episodes")
        return library.details(episode.id).first()
    }

    /** What is open, and then each time the library knows more about it */
    fun follow(open: Details): Flow<NowPlaying> = combine(newest(open), around(open.item)) { details, around ->
        NowPlaying(details.item, version(details), details.chapters, around.previous, around.next)
    }

    /** What is stored can be from before the server made its previews, or got another file. Without an answer it stays as it is */
    private fun newest(open: Details): Flow<Details> = library.details(open.item.id).orError()
        .mapNotNull { state -> state.value?.takeIf { it.versions.isNotEmpty() } }
        .onStart { emit(open) }

    private fun version(details: Details) = details.versions.find { it.id == choice.version }
        ?: details.versions.firstOrNull()
        ?: throw CoreException.Unplayable("${details.item.id} has no file")

    /** Playing does not wait for them. Without an answer there are only no buttons for them */
    private fun around(item: Item): Flow<Around> {
        val series = item.seriesId ?: return flowOf(Around())
        return library.find(Query.EpisodesAround(series, item.id), 3).orError()
            .map { it.value.orEmpty().around(item) }
            .onStart { emit(Around()) }
    }

    private fun List<Item>.around(item: Item): Around {
        val place = indexOfFirst { it.id == item.id }
        return if (place < 0) Around() else Around(getOrNull(place - 1), getOrNull(place + 1))
    }

    private class Around(val previous: Item? = null, val next: Item? = null)
}
