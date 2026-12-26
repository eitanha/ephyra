package ephyra.tv.player

import androidx.media3.common.Player
import java.lang.reflect.Proxy
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** A film that is at [position] for as long as nobody seeks. Everything that is not here fails */
class FakePlayer(var position: Duration = Duration.ZERO) : Player by nothing() {
    private var plays = true

    override fun getCurrentPosition() = position.inWholeMilliseconds
    override fun getPlayWhenReady() = plays
    override fun isPlaying() = plays

    override fun play() {
        plays = true
    }

    override fun pause() {
        plays = false
    }

    override fun seekTo(positionMs: Long) {
        position = positionMs.milliseconds
    }
}

private fun nothing() = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
    error("FakePlayer has no ${method.name}")
} as Player
