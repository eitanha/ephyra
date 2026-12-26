package ephyra.shared.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.Log.Logger
import androidx.media3.common.util.UnstableApi
import ephyra.shared.core.Log

/** Sends ExoPlayer's problems to our log. What it says besides them can hold the headers of a request, so that stays out */
@OptIn(UnstableApi::class)
internal object PlayerLog : Logger {
    override fun d(tag: String, message: String, throwable: Throwable?) = Unit

    override fun i(tag: String, message: String, throwable: Throwable?) = Unit

    override fun w(tag: String, message: String, throwable: Throwable?) = Log.warn(tag, line(message, throwable))

    override fun e(tag: String, message: String, throwable: Throwable?) = Log.error(tag, line(message, throwable))

    private fun line(message: String, throwable: Throwable?) = if (throwable == null) message else "$message: $throwable"
}
