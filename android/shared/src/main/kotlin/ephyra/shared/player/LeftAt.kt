package ephyra.shared.player

import android.os.Bundle
import ephyra.core.ItemId
import ephyra.core.PlaybackTracks

/** Where the user left a film, to go on from there when they come back to it */
data class LeftAt(val item: ItemId, val positionMs: ULong, val paused: Boolean, val tracks: PlaybackTracks) {
    /** Android keeps this when it closes the app in the background */
    fun toBundle() = Bundle().apply {
        putString(ITEM, item)
        putLong(POSITION, positionMs.toLong())
        putBoolean(PAUSED, paused)
        tracks.audio?.let { putInt(AUDIO, it.toInt()) }
        tracks.subtitles?.let { putInt(SUBTITLES, it.toInt()) }
    }

    companion object {
        private const val ITEM = "item"
        private const val POSITION = "position"
        private const val PAUSED = "paused"
        private const val AUDIO = "audio"
        private const val SUBTITLES = "subtitles"

        /** Null when [saved] holds none, because the film was not open yet */
        fun of(saved: Bundle): LeftAt? {
            val item = saved.getString(ITEM) ?: return null
            val tracks = PlaybackTracks(saved.number(AUDIO), saved.number(SUBTITLES))
            return LeftAt(item, saved.getLong(POSITION).toULong(), saved.getBoolean(PAUSED), tracks)
        }

        private fun Bundle.number(key: String) = if (containsKey(key)) getInt(key).toUInt() else null
    }
}
