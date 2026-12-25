package ephyra.shared.player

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
internal class StreamTracks(private val player: Player, private val stream: PlaybackStream) : Player.Listener {
    private var wanted = stream.tracks

    init {
        player.addListener(this)
        select()
    }

    fun select(tracks: PlaybackTracks) {
        wanted = tracks
        select()
    }

    fun close() = player.removeListener(this)

    override fun onTracksChanged(tracks: Tracks) = select()

    private fun select() {
        val found = player.currentTracks
        val parameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, wanted.subtitles == null)

        for (group in listOfNotNull(audio(found), subtitles(found))) {
            parameters.setOverrideForType(TrackSelectionOverride(group, 0))
        }
        player.trackSelectionParameters = parameters.build()
    }

    /** Null when the stream has only one. Then ExoPlayer needs no help */
    private fun audio(found: Tracks): TrackGroup? =
        found.of(C.TRACK_TYPE_AUDIO).getOrNull(stream.audio.indexOf(wanted.audio))

    private fun subtitles(found: Tracks): TrackGroup? {
        val (files, inside) = found.of(C.TRACK_TYPE_TEXT).partition { FILE in it.formatId }
        val file = files.find { it.formatId.endsWith(fileId(wanted.subtitles ?: return null)) }
        val place = stream.subtitles.filter { it.file == null }.indexOfFirst { it.index == wanted.subtitles }
        return file ?: inside.getOrNull(place)
    }

    /** In the order of the file, which is also the server's */
    private fun Tracks.of(type: Int) = groups.filter { it.type == type }.map { it.mediaTrackGroup }

    /** What the track has in the file, or what we gave it. ExoPlayer puts a number of its own in front */
    private val TrackGroup.formatId get() = getFormat(0).id.orEmpty()

    companion object {
        private const val FILE = "file-"

        /** Names a subtitle file, to find it again among ExoPlayer's tracks */
        fun fileId(index: UInt) = "$FILE$index"
    }
}
