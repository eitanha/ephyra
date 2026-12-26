package ephyra.shared.playback.subtitles

import ephyra.core.PlaybackStream
import ephyra.core.SubtitleFormat
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers.Companion.toHeaders
import okhttp3.Request
import okhttp3.Response

/**
 * Gets the fonts of one [stream] that does not have them inside, and passes each on to [onFontLoaded].
 *
 * They have to be there before the styled subtitles are, since libass keeps the font it first drew a style with. The film waits for
 * that, but not longer than [timeout], which is provisional. For a font that is missing, libass takes one of the device.
 */
internal class SubtitleFontLoader(
    private val httpClient: Call.Factory,
    private val stream: PlaybackStream,
    private val onFontLoaded: (name: String, font: ByteArray) -> Unit,
    private val onError: (String) -> Unit,
    private val timeout: Duration = 5.seconds,
) {
    private val assUrls = stream.subtitles.mapNotNull { it.file }.filter { it.format == SubtitleFormat.ASS }.map { it.url }

    /** Counts those that still load. They are downloaded once, however often the subtitles are opened */
    private val remaining by lazy { CountDownLatch(stream.fonts.size).also(::download) }

    /** Called right before the file at [url] is opened, on the thread that loads it */
    fun awaitFonts(url: String) {
        if (url !in assUrls) return
        val isComplete = remaining.await(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        if (!isComplete) onError("${remaining.count} of ${stream.fonts.size} take too long")
    }

    private fun download(remaining: CountDownLatch) = stream.fonts.forEach { url ->
        val request = Request.Builder().url(url).headers(stream.headers.toHeaders()).build()
        httpClient.newCall(request).enqueue(FontCallback(url, remaining))
    }

    private inner class FontCallback(private val url: String, private val remaining: CountDownLatch) : Callback {
        override fun onFailure(call: Call, e: IOException) {
            onError("$url: $e")
            remaining.countDown()
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                val font = response.use { if (it.isSuccessful) it.body?.bytes() else null }
                if (font == null) onError("$url: ${response.code}") else onFontLoaded(url, font)
            } catch (e: IOException) {
                onError("$url: $e")
            }
            remaining.countDown()
        }
    }
}
