package ephyra.shared.player

import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** What a page shows of a player, besides its position. It is [open] once it has a film. [waiting] is for data, also when it is [paused] */
data class PlayerStatus(val open: Boolean = false, val paused: Boolean = false, val waiting: Boolean = true, val lengthMs: Long? = null)

fun Player.status(): Flow<PlayerStatus> = callbackFlow {
    fun tell() {
        val open = playbackState != Player.STATE_IDLE
        val waiting = playbackState == Player.STATE_BUFFERING || !open
        trySend(PlayerStatus(open, !playWhenReady, waiting, duration.takeIf { it != C.TIME_UNSET }))
    }

    val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = tell()
    }
    addListener(listener)
    tell()
    awaitClose { removeListener(listener) }
}.conflate().distinctUntilChanged()
