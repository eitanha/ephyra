package ephyra.shared.features.player

import android.os.Bundle
import ephyra.core.ItemId
import ephyra.core.PlaybackTracks
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Where the user left a film, to go on from there when they come back to it */
data class PlaybackSnapshot(val itemId: ItemId, val position: Duration, val isPaused: Boolean, val tracks: PlaybackTracks) {
    /** Android keeps this when it closes the app in the background */
    fun toBundle() = Bundle().apply {
        putString(ITEM, itemId)
        putLong(POSITION, position.inWholeMilliseconds)
        putBoolean(PAUSED, isPaused)
        tracks.audio?.let { putInt(AUDIO, it.toInt()) }
        tracks.subtitles?.let { putInt(SUBTITLES, it.toInt()) }
    }

    companion object {
        private const val ITEM = "item"
        private const val POSITION = "position"
        private const val PAUSED = "paused"
        private const val AUDIO = "audio"
        private const val SUBTITLES = "subtitles"

        /** Null when [bundle] holds none, because the film was not open yet */
        fun fromBundle(bundle: Bundle): PlaybackSnapshot? {
            val itemId = bundle.getString(ITEM) ?: return null
            val tracks = PlaybackTracks(bundle.getUIntOrNull(AUDIO), bundle.getUIntOrNull(SUBTITLES))
            return PlaybackSnapshot(itemId, bundle.getLong(POSITION).milliseconds, bundle.getBoolean(PAUSED), tracks)
        }

        private fun Bundle.getUIntOrNull(key: String) = if (containsKey(key)) getInt(key).toUInt() else null
    }
}
