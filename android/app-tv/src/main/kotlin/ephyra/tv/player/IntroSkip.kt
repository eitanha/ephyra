package ephyra.tv.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import ephyra.core.Intro
import ephyra.shared.playback.position
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.delay

/** How often it looks where the film is */
private val TICK = 250.milliseconds

/** How long the button stays */
private val SHOW_FOR = 5.seconds

/** Offers to skip the intro when it starts, for a few seconds. [over] runs just before the offer is gone */
class IntroSkip(private val player: Player, private val over: () -> Unit) {
    /** Where the film goes on after the intro. Null when there is no offer */
    var to by mutableStateOf<Duration?>(null)
        private set

    /** How long the button still stays. It is only full again once the film leaves the intro, so going back into it offers it again */
    private var remaining = SHOW_FOR

    suspend fun watch(intro: Intro) {
        val start = intro.start.toKotlinDuration()
        val end = intro.end.toKotlinDuration()
        while (true) {
            val plays = player.position in start..<end
            if (!plays) remaining = SHOW_FOR
            show(end.takeIf { plays && remaining.isPositive() })
            delay(TICK)
            if (to != null && player.isPlaying) remaining -= TICK // A paused film does not use it up
        }
    }

    fun close() {
        remaining = Duration.ZERO
        show(null)
    }

    private fun show(now: Duration?) {
        if (to != null && now == null) over()
        to = now
    }
}
