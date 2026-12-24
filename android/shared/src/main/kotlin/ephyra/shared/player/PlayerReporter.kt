package ephyra.shared.player

import android.os.Handler
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import ephyra.core.PlayerEvent
import ephyra.core.PlayerEventSender

/** How often to say where the player is */
private const val EVERY_MS = 1000L

/** Tells the core what the player does with one stream */
internal class PlayerReporter(private val player: Player, private val events: PlayerEventSender) : Player.Listener {
    private val clock = Handler(player.applicationLooper)

    init {
        player.addListener(this)
        tick()
    }

    fun close() {
        player.removeListener(this)
        clock.removeCallbacksAndMessages(null)
        events.close()
    }

    /** Not `isPlaying`, which also turns false while the player waits for data */
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
        events.send(if (playWhenReady) PlayerEvent.Playing else PlayerEvent.Paused)

    override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) = position()

    override fun onPlaybackStateChanged(state: Int) {
        if (state != Player.STATE_ENDED) return
        position()
        events.send(PlayerEvent.Ended)
    }

    override fun onPlayerError(error: PlaybackException) =
        events.send(PlayerEvent.Failed("${error.errorCodeName}, ${error.cause}"))

    private fun tick() {
        position()
        clock.postDelayed(::tick, EVERY_MS)
    }

    private fun position() = events.send(PlayerEvent.Position(player.currentPosition.coerceAtLeast(0).toULong()))
}
