package ephyra.shared.core

import ephyra.core.CoreSavedTracksInterface
import ephyra.core.Item
import ephyra.core.ItemId
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection

/** Keeps every choice, with the item and the version it was made in */
class FakeSavedTracks : CoreSavedTracksInterface {
    val choices = mutableListOf<Triple<ItemId, String, PlaybackSelection>>()

    override suspend fun choose(item: Item, version: MediaVersion, selection: PlaybackSelection) {
        choices += Triple(item.id, version.id, selection)
    }
}
