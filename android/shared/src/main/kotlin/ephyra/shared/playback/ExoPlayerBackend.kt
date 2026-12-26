package ephyra.shared.playback

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.core.net.toUri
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
import ephyra.core.PlaybackStart
import ephyra.core.PlaybackStream
import ephyra.core.PlaybackTracks
import ephyra.core.PlayerEventSender
import ephyra.core.SubtitleFile
import ephyra.core.SubtitleFormat
import ephyra.shared.ByteSize.Companion.mebibytes
import ephyra.shared.core.Log
import ephyra.shared.playback.subtitles.AssSubtitles
import ephyra.shared.playback.subtitles.SubtitleFontLoader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient

/** How much video waits in memory. ExoPlayer would take twice as much, and a TV has little. Provisional */
private val BUFFER_SIZE = 64.mebibytes

/** Plays what the core asks for */
@OptIn(UnstableApi::class)
class ExoPlayerBackend(
    override val player: ExoPlayer,
    private val httpClient: OkHttpClient,
    private val probe: CapabilityProbe,
    override val assSubtitles: AssSubtitles,
) : VideoPlayer {
    private val mainHandler = Handler(player.applicationLooper)
    private val selectedTracks = MutableStateFlow<PlaybackTracks?>(null)
    private var reporter: PlayerEventReporter? = null
    private var trackSelector: StreamTrackSelector? = null

    override val tracks = selectedTracks.asStateFlow()

    override fun capabilities() = probe.capabilities()

    override fun load(stream: PlaybackStream, start: PlaybackStart, events: PlayerEventSender) = onMain {
        closeStream()
        player.setMediaSource(createMediaSource(stream), start.position.toMillis())
        player.playWhenReady = !start.paused
        reporter = PlayerEventReporter(player, events)
        trackSelector = StreamTrackSelector(player, stream)
        selectedTracks.value = stream.tracks

        player.prepare()
    }

    override fun select(tracks: PlaybackTracks) = onMain {
        trackSelector?.select(tracks)
        selectedTracks.value = tracks
    }

    override fun stop() = onMain {
        closeStream()
        player.stop()
    }

    override fun release() {
        closeStream()
        player.release()
        assSubtitles.release()
    }

    /** Nobody may hear about this stream once there is another one */
    private fun closeStream() {
        reporter?.close()
        trackSelector?.close()
        assSubtitles.clear()
        reporter = null
        trackSelector = null
    }

    private fun createMediaSource(stream: PlaybackStream): MediaSource {
        val httpFactory = OkHttpDataSource.Factory(httpClient).setDefaultRequestProperties(stream.headers)
        val files = stream.subtitles.mapNotNull { track -> track.file?.let { subtitleConfiguration(track.index, it) } }
        val item = MediaItem.Builder().setUri(stream.url).setSubtitleConfigurations(files).build()
        val fontLoader = SubtitleFontLoader(httpClient, stream, assSubtitles::addFont, onError = { Log.warn("fonts", it) })
        val dataSourceFactory = ResolvingDataSource.Factory(httpFactory) { request -> request.also { fontLoader.awaitFonts(it.uri.toString()) } }
        return assSubtitles.createMediaSourceFactory(dataSourceFactory).createMediaSource(item)
    }

    /** ExoPlayer downloads the file once it is selected */
    private fun subtitleConfiguration(index: UInt, file: SubtitleFile) = SubtitleConfiguration.Builder(file.url.toUri())
        .setId(StreamTrackSelector.fileId(index))
        .setMimeType(mimeType(file.format))
        .build()

    /** The core calls from its own threads, and ExoPlayer is only for this one */
    private fun onMain(action: () -> Unit) {
        mainHandler.post(action)
    }

    companion object {
        /** An ExoPlayer for movies: it asks for the sound, and pauses when another app takes it */
        fun createPlayer(context: Context, assSubtitles: AssSubtitles): ExoPlayer {
            val audioAttributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
            val loadControl = DefaultLoadControl.Builder().setTargetBufferBytes(BUFFER_SIZE.inWholeBytes.toInt()).build()

            return ExoPlayer.Builder(context, assSubtitles.createRenderersFactory(context))
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .build()
                .also(assSubtitles::attachTo)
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
