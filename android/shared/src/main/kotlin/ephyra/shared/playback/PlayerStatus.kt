package ephyra.shared.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** What a page shows of a player, besides its position. It [isOpen] once it has a film. It can be [isBuffering] and [isPaused] at once */
data class PlayerStatus(val isOpen: Boolean = false, val isPaused: Boolean = false, val isBuffering: Boolean = true, val duration: Duration? = null)

fun Player.status(): Flow<PlayerStatus> = callbackFlow {
    fun emitStatus() {
        val isOpen = playbackState != Player.STATE_IDLE
        val isBuffering = playbackState == Player.STATE_BUFFERING || !isOpen
        trySend(PlayerStatus(isOpen, !playWhenReady, isBuffering, duration.takeIf { it != C.TIME_UNSET }?.milliseconds))
    }

    val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = emitStatus()
    }
    addListener(listener)
    emitStatus()
    awaitClose { removeListener(listener) }
}.conflate().distinctUntilChanged()
