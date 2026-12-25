package ephyra.shared.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import ephyra.core.Intro
import kotlinx.coroutines.delay

/** How often it looks where the film is, in ms */
private const val TICK = 250L

/** How long the button stays, in ms */
private const val SHOW_FOR = 5_000L

/** Offers to skip the intro when it starts, for a few seconds. [over] runs just before the offer is gone */
class IntroSkip(private val player: Player, private val over: () -> Unit = {}) {
    /** Where the film goes on after the intro. Null when there is no offer */
    var to by mutableStateOf<Long?>(null)
        private set

    /** How long the button still stays. It is only full again once the film leaves the intro, so going back into it offers it again */
    private var leftMs = SHOW_FOR

    suspend fun watch(intro: Intro) {
        while (true) {
            val plays = player.currentPosition in intro.startMs.toLong() until intro.endMs.toLong()
            if (!plays) leftMs = SHOW_FOR
            show(intro.endMs.toLong().takeIf { plays && leftMs > 0 })
            delay(TICK)
            if (to != null && player.isPlaying) leftMs -= TICK // A paused film does not use it up
        }
    }

    fun close() {
        leftMs = 0
        show(null)
    }

    private fun show(now: Long?) {
        if (to != null && now == null) over()
        to = now
    }
}
