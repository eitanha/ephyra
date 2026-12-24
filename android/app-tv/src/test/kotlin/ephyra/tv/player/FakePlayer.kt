package ephyra.tv.player

import androidx.media3.common.Player
import java.lang.reflect.Proxy

/** A film that is at [atMs] for as long as nobody seeks. Everything that is not here fails */
class FakePlayer(var atMs: Long = 0) : Player by nothing() {
    private var plays = true

    override fun getCurrentPosition() = atMs
    override fun getPlayWhenReady() = plays
    override fun isPlaying() = plays

    override fun play() {
        plays = true
    }

    override fun pause() {
        plays = false
    }

    override fun seekTo(positionMs: Long) {
        atMs = positionMs
    }
}

private fun nothing() = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
    error("FakePlayer has no ${method.name}")
} as Player
