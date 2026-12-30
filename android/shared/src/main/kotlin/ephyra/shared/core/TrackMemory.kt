package ephyra.shared.core

import ephyra.core.CoreException
import ephyra.core.CoreTrackMemoryInterface
import ephyra.core.Item
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext

/** A track that the user chose in a menu, for one version of [item] */
data class SelectedTrack(val item: Item, val version: MediaVersion, val selection: PlaybackSelection)

/** Remembers the tracks that the user chooses. In an episode, the others of its series then start with them too */
class TrackMemory(private val core: CoreTrackMemoryInterface, private val dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    private val mutableSelectedTracks = MutableSharedFlow<SelectedTrack>()

    /** Each track as the user chooses it, for the pages that are still open */
    val selectedTracks: Flow<SelectedTrack> = mutableSelectedTracks

    /** When it cannot be saved, the choice still holds for what plays now, and for the open pages */
    suspend fun choose(track: SelectedTrack) {
        mutableSelectedTracks.emit(track)
        try {
            withContext(dispatcher) { core.choose(track.item, track.version, track.selection) }
        } catch (error: CoreException) {
            Log.warn("tracks", "cannot remember the track: $error")
        }
    }
}
