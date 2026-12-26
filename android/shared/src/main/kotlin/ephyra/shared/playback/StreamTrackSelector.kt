package ephyra.shared.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import ephyra.core.PlaybackStream
import ephyra.core.PlaybackTracks

/**
 * Finds the server's tracks in one stream, and selects them.
 *
 * ExoPlayer knows its tracks once it has read the start of the file, so this selects again whenever they change.
 */
@OptIn(UnstableApi::class)
internal class StreamTrackSelector(private val player: Player, private val stream: PlaybackStream) : Player.Listener {
    private var selectedTracks = stream.tracks

    init {
        player.addListener(this)
        select()
    }

    fun select(tracks: PlaybackTracks) {
        selectedTracks = tracks
        select()
    }

    fun close() = player.removeListener(this)

    override fun onTracksChanged(tracks: Tracks) = select()

    private fun select() {
        val availableTracks = player.currentTracks
        val parameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, selectedTracks.subtitles == null)

        for (group in listOfNotNull(audio(availableTracks), subtitles(availableTracks))) {
            parameters.setOverrideForType(TrackSelectionOverride(group, 0))
        }
        player.trackSelectionParameters = parameters.build()
    }

    /** Null when the stream has only one. Then ExoPlayer needs no help */
    private fun audio(availableTracks: Tracks): TrackGroup? =
        availableTracks.ofType(C.TRACK_TYPE_AUDIO).getOrNull(stream.audio.indexOf(selectedTracks.audio))

    private fun subtitles(availableTracks: Tracks): TrackGroup? {
        val (files, embedded) = availableTracks.ofType(C.TRACK_TYPE_TEXT).partition { FILE_ID_PREFIX in it.formatId }
        val file = files.find { it.formatId.endsWith(fileId(selectedTracks.subtitles ?: return null)) }
        val index = stream.subtitles.filter { it.file == null }.indexOfFirst { it.index == selectedTracks.subtitles }
        return file ?: embedded.getOrNull(index)
    }

    /** In the order of the file, which is also the server's */
    private fun Tracks.ofType(type: Int) = groups.filter { it.type == type }.map { it.mediaTrackGroup }

    /** What the track has in the file, or what we gave it. ExoPlayer puts a number of its own in front */
    private val TrackGroup.formatId get() = getFormat(0).id.orEmpty()

    companion object {
        private const val FILE_ID_PREFIX = "file-"

        /** Names a subtitle file, to find it again among ExoPlayer's tracks */
        fun fileId(index: UInt) = "$FILE_ID_PREFIX$index"
    }
}
