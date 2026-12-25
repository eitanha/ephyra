package ephyra.mobile.player

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import java.lang.reflect.Proxy

/** At the start of a film, and it does nothing */
fun player() = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
    when (method.returnType) {
        PlaybackParameters::class.java -> PlaybackParameters.DEFAULT
        Long::class.java -> 0L
        else -> null
    }
} as Player
