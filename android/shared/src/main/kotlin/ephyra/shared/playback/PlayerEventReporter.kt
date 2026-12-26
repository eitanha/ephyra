package ephyra.shared.playback

import android.os.Handler
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import ephyra.core.PlayerEvent
import ephyra.core.PlayerEventSender
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/** How often to say where the player is */
private val POSITION_INTERVAL = 1.seconds

/** Tells the core what the player does with one stream */
internal class PlayerEventReporter(private val player: Player, private val events: PlayerEventSender) : Player.Listener {
    private val handler = Handler(player.applicationLooper)

    init {
        player.addListener(this)
        tick()
    }

    fun close() {
        player.removeListener(this)
        handler.removeCallbacksAndMessages(null)
        events.close()
    }

    /** Not `isPlaying`, which also turns false while the player waits for data */
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
        events.send(if (playWhenReady) PlayerEvent.Playing else PlayerEvent.Paused)

    override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) = reportPosition()

    override fun onPlaybackStateChanged(state: Int) {
        if (state != Player.STATE_ENDED) return
        reportPosition()
        events.send(PlayerEvent.Ended)
    }

    override fun onPlayerError(error: PlaybackException) =
        events.send(PlayerEvent.Failed("${error.errorCodeName}, ${error.cause}"))

    private fun tick() {
        reportPosition()
        handler.postDelayed(::tick, POSITION_INTERVAL.inWholeMilliseconds)
    }

    private fun reportPosition() = events.send(PlayerEvent.Position(player.position.toJavaDuration()))
}
