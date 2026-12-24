package ephyra.tv.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import ephyra.core.Intro
import kotlinx.coroutines.delay

/** How often it looks where the film is, in ms */
private const val TICK = 250L

/** Knows whether the intro plays, and where it ends. [over] runs just before it is gone */
class IntroSkip(private val player: Player, private val over: () -> Unit) {
    /** Where the film goes on after the intro. Null when it does not play, or when the user closed the button */
    var to by mutableStateOf<Long?>(null)
        private set

    /** Until the film leaves the intro, so going back into it offers it again */
    private var closed = false

    suspend fun watch(intro: Intro) {
        while (true) {
            val plays = player.currentPosition in intro.startMs.toLong() until intro.endMs.toLong()
            if (!plays) closed = false
            show(intro.endMs.toLong().takeIf { plays && !closed })
            delay(TICK)
        }
    }

    fun close() {
        closed = true
        show(null)
    }

    private fun show(now: Long?) {
        if (to != null && now == null) over()
        to = now
    }
}
