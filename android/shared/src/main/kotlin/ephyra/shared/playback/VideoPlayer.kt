package ephyra.shared.playback

import androidx.media3.common.Player
import ephyra.core.PlaybackTracks
import ephyra.core.PlayerBackend
import ephyra.shared.playback.subtitles.AssSubtitles
import kotlinx.coroutines.flow.StateFlow

/** A player for the core and for a page. The page plays, pauses and seeks on [player] itself */
interface VideoPlayer : PlayerBackend {
    val player: Player

    /** Draws over the picture of [player] what Media3 cannot */
    val assSubtitles: AssSubtitles

    /** The tracks that play, by the server's numbers. Null until a video was opened */
    val tracks: StateFlow<PlaybackTracks?>

    fun release()
}
