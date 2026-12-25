package ephyra.shared.player

import ephyra.core.PlaybackStream
import ephyra.core.SubtitleFormat
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers.Companion.toHeaders
import okhttp3.Request
import okhttp3.Response

/**
 * Gets the fonts of one [stream] that does not have them inside, and passes each on to [add].
 *
 * They have to be there before the styled subtitles are, since libass keeps the font it first drew a style with. The film waits for
 * that, but not longer than [waitMs], which is provisional. For a font that is missing, libass takes one of the device.
 */
internal class StreamFonts(
    private val http: Call.Factory,
    private val stream: PlaybackStream,
    private val add: (name: String, font: ByteArray) -> Unit,
    private val problem: (String) -> Unit,
    private val waitMs: Long = 5000,
) {
    private val styled = stream.subtitles.mapNotNull { it.file }.filter { it.format == SubtitleFormat.ASS }.map { it.url }

    /** Counts those that still load. They are downloaded once, however often the subtitles are opened */
    private val missing by lazy { CountDownLatch(stream.fonts.size).also(::download) }

    /** Called right before the file at [url] is opened, on the thread that loads it */
    fun before(url: String) {
        if (url !in styled) return
        val complete = missing.await(waitMs, TimeUnit.MILLISECONDS)
        if (!complete) problem("${missing.count} of ${stream.fonts.size} take too long")
    }

    private fun download(missing: CountDownLatch) = stream.fonts.forEach { url ->
        val request = Request.Builder().url(url).headers(stream.headers.toHeaders()).build()
        http.newCall(request).enqueue(Arrival(url, missing))
    }

    private inner class Arrival(private val url: String, private val missing: CountDownLatch) : Callback {
        override fun onFailure(call: Call, e: IOException) {
            problem("$url: $e")
            missing.countDown()
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                val font = response.use { if (it.isSuccessful) it.body?.bytes() else null }
                if (font == null) problem("$url: ${response.code}") else add(url, font)
            } catch (e: IOException) {
                problem("$url: $e")
            }
            missing.countDown()
        }
    }
}
