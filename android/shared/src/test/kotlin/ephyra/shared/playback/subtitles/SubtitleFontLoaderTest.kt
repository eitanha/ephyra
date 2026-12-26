package ephyra.shared.playback.subtitles

import ephyra.core.PlaybackStream
import ephyra.core.PlaybackSubtitles
import ephyra.core.PlaybackTracks
import ephyra.core.SubtitleFile
import ephyra.core.SubtitleFormat
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleFontLoaderTest {
    private val asked = CopyOnWriteArrayList<Request>()
    private val added = ConcurrentHashMap<String, String>()
    private val problems = CopyOnWriteArrayList<String>()

    @Test
    fun `the fonts are there before the styled subtitles are opened`() {
        val fonts = fonts { "letters of ${it.url.encodedPath}" }

        fonts.awaitFonts(STYLED)

        assertEquals(mapOf(CINZEL to "letters of /cinzel", SIGNS to "letters of /signs"), added)
        assertEquals(setOf("the token"), asked.mapNotNull { it.header("Authorization") }.toSet())
    }

    @Test
    fun `nothing is downloaded for the video or for plain subtitles`() {
        val fonts = fonts { "" }

        for (url in listOf(VIDEO, PLAIN)) fonts.awaitFonts(url)

        assertTrue(asked.isEmpty())
    }

    @Test
    fun `they are downloaded once, however often the subtitles are opened`() {
        val fonts = fonts { "" }

        repeat(3) { fonts.awaitFonts(STYLED) }

        assertEquals(2, asked.size)
    }

    @Test
    fun `without one of them the subtitles still open`() {
        val fonts = fonts { if (it.url.encodedPath == "/signs") null else throw IOException("no connection") }

        fonts.awaitFonts(STYLED)

        assertTrue(added.isEmpty())
        assertEquals(setOf("$CINZEL: java.io.IOException: no connection", "$SIGNS: 404"), problems.toSet())
    }

    @Test
    fun `a film does not wait forever, and a font that is late still arrives`() {
        val answer = CountDownLatch(1)
        val fonts = fonts(timeout = 20.milliseconds) { answer.await(); "late" }

        fonts.awaitFonts(STYLED)
        assertEquals(listOf("2 of 2 take too long"), problems)

        answer.countDown()
        val end = System.nanoTime() + 5_000_000_000
        while (added.size < 2 && System.nanoTime() < end) Thread.sleep(5)
        assertEquals(setOf("late"), added.values.toSet())
    }

    /** [answer] is what the server has at an address. Null when it has nothing there */
    private fun fonts(timeout: Duration = 5.seconds, answer: (Request) -> String?): SubtitleFontLoader {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            asked += chain.request()
            val body = answer(chain.request())
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 404 else 200)
                .message("")
                .body(body.orEmpty().toResponseBody())
                .build()
        }.build()
        return SubtitleFontLoader(http, stream, onFontLoaded = { name, font -> added[name] = font.decodeToString() }, onError = problems::add, timeout)
    }

    private val stream = PlaybackStream(
        url = VIDEO,
        headers = mapOf("Authorization" to "the token"),
        audio = emptyList(),
        subtitles = listOf(
            PlaybackSubtitles(3u, SubtitleFile(STYLED, SubtitleFormat.ASS)),
            PlaybackSubtitles(4u, SubtitleFile(PLAIN, SubtitleFormat.SUB_RIP)),
            PlaybackSubtitles(5u, null),
        ),
        fonts = listOf(CINZEL, SIGNS),
        tracks = PlaybackTracks(null, 3u),
    )

    private companion object {
        const val VIDEO = "http://server/master.m3u8"
        const val STYLED = "http://server/3.ass"
        const val PLAIN = "http://server/4.srt"
        const val CINZEL = "http://server/cinzel"
        const val SIGNS = "http://server/signs"
    }
}
