package ephyra.shared.player

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaItem.SubtitleConfiguration
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource
import androidx.core.net.toUri
import ephyra.core.PlaybackStart
import ephyra.core.PlaybackStream
import ephyra.core.PlaybackTracks
import ephyra.core.PlayerEventSender
import ephyra.core.SubtitleFile
import ephyra.core.SubtitleFormat
import ephyra.shared.core.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient

/** How much video waits in memory, in bytes. ExoPlayer would take twice as much, and a TV has little. Provisional */
private const val BUFFER = 64 * 1024 * 1024

/** Plays what the core asks for */
@OptIn(UnstableApi::class)
class ExoPlayerBackend(
    override val player: ExoPlayer,
    private val http: OkHttpClient,
    private val probe: CapabilityProbe,
    override val styled: StyledSubtitles,
) : VideoPlayer {
    private val main = Handler(player.applicationLooper)
    private val playing = MutableStateFlow<PlaybackTracks?>(null)
    private var reporter: PlayerReporter? = null
    private var stream: StreamTracks? = null

    override val tracks = playing.asStateFlow()

    override fun capabilities() = probe.capabilities()

    override fun load(stream: PlaybackStream, start: PlaybackStart, events: PlayerEventSender) = onMain {
        close()
        player.setMediaSource(source(stream), start.positionMs.toLong())
        player.playWhenReady = !start.paused
        reporter = PlayerReporter(player, events)
        this.stream = StreamTracks(player, stream)
        playing.value = stream.tracks

        player.prepare()
    }

    override fun select(tracks: PlaybackTracks) = onMain {
        stream?.select(tracks)
        playing.value = tracks
    }

    override fun stop() = onMain {
        close()
        player.stop()
    }

    override fun release() {
        close()
        player.release()
        styled.release()
    }

    /** Nobody may hear about this stream once there is another one */
    private fun close() {
        reporter?.close()
        stream?.close()
        styled.clear()
        reporter = null
        stream = null
    }

    private fun source(stream: PlaybackStream): MediaSource {
        val connection = OkHttpDataSource.Factory(http).setDefaultRequestProperties(stream.headers)
        val files = stream.subtitles.mapNotNull { track -> track.file?.let { configuration(track.index, it) } }
        val item = MediaItem.Builder().setUri(stream.url).setSubtitleConfigurations(files).build()
        val fonts = StreamFonts(http, stream, styled::addFont, problem = { Log.warn("fonts", it) })
        val fontsFirst = ResolvingDataSource.Factory(connection) { request -> request.also { fonts.before(it.uri.toString()) } }
        return styled.sources(fontsFirst).createMediaSource(item)
    }

    /** ExoPlayer downloads the file once it is selected */
    private fun configuration(index: UInt, file: SubtitleFile) = SubtitleConfiguration.Builder(file.url.toUri())
        .setId(StreamTracks.fileId(index))
        .setMimeType(mimeType(file.format))
        .build()

    /** The core calls from its own threads, and ExoPlayer is only for this one */
    private fun onMain(action: () -> Unit) {
        main.post(action)
    }

    companion object {
        /** An ExoPlayer for movies: it asks for the sound, and pauses when another app takes it */
        fun player(context: Context, styled: StyledSubtitles): ExoPlayer {
            val movie = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
            val control = DefaultLoadControl.Builder().setTargetBufferBytes(BUFFER).build()

            return ExoPlayer.Builder(context, styled.renderers(context))
                .setLoadControl(control)
                .setAudioAttributes(movie, true)
                .setHandleAudioBecomingNoisy(true)
                .build()
                .also(styled::follow)
        }
    }
}

private fun mimeType(format: SubtitleFormat) = when (format) {
    SubtitleFormat.SUB_RIP -> MimeTypes.APPLICATION_SUBRIP
    SubtitleFormat.WEB_VTT -> MimeTypes.TEXT_VTT
    SubtitleFormat.ASS -> MimeTypes.TEXT_SSA
    SubtitleFormat.MOV_TEXT -> MimeTypes.APPLICATION_TX3G
    SubtitleFormat.PGS -> MimeTypes.APPLICATION_PGS
    SubtitleFormat.VOB_SUB -> MimeTypes.APPLICATION_VOBSUB
    SubtitleFormat.DVB -> MimeTypes.APPLICATION_DVBSUBS
}
