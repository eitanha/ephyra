package ephyra.shared.playback.subtitles

import android.content.Context
import android.system.Os
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import ephyra.shared.ByteSize.Companion.mebibytes
import io.github.peerless2012.ass.AssTexType
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.AssHandlerConfig
import io.github.peerless2012.ass.media.kt.withAssSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.type.AssRenderType
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import kotlin.time.Duration.Companion.milliseconds

/** How many drawn letters stay in memory. The library would keep four times as many, and a TV has little. Provisional */
private val GLYPH_CACHE_SIZE = 32.mebibytes

/** How often a film that stands still is drawn on. Provisional */
private val PAUSED_RENDER_INTERVAL = 100.milliseconds

/** A time without subtitles */
private val BEFORE_VIDEO = (-1).milliseconds

/** Draws the styled subtitles (ASS) of one player with libass, over its picture. All others stay with Media3 */
@OptIn(UnstableApi::class)
class AssSubtitles(context: Context) {
    private val libass = AssHandler(AssRenderType.OVERLAY_OPEN_GL, AssHandlerConfig(cacheSize = GLYPH_CACHE_SIZE.inWholeMebibytes.toInt()))
    private val parserFactory = AssSubtitleParserFactory(libass)

    init {
        // Where libass keeps its list of the device's fonts. Without it, it reads all of them again for each film
        Os.setenv("XDG_CACHE_HOME", context.cacheDir.path, true)
    }

    /** What ExoPlayer draws and plays with. One more among them tells libass which moment to draw */
    fun createRenderersFactory(context: Context): RenderersFactory = DefaultRenderersFactory(context).withAssSupport(libass)

    /** Has to be called once, with the player that has the renderers of [createRenderersFactory] */
    fun attachTo(player: ExoPlayer) = libass.init(player)

    /** Opens videos, and gives libass the styled subtitles and the fonts in them */
    fun createMediaSourceFactory(dataSourceFactory: DataSource.Factory): MediaSource.Factory =
        DefaultMediaSourceFactory(dataSourceFactory, ExtractorsFactory(::createExtractors)).setSubtitleParserFactory(parserFactory)

    /** ExoPlayer's own, except for the one that opens an MKV. libass-android has `withAssMkvSupport` for this, without what is compressed */
    private fun createExtractors(): Array<Extractor> = DefaultExtractorsFactory().createExtractors()
        .map { if (it is MatroskaExtractor) CompressedSubtitleExtractor(parserFactory, libass, BlockDecompressor()) else it }
        .toTypedArray()

    fun addFont(name: String, font: ByteArray) = libass.addFont(name, font)

    /** What to put over the picture of [player] */
    fun createView(context: Context, player: Player): View = AssSubtitleLayer(context, player, libass)

    /** Frees what the last video needed. The library itself only does so at some later time */
    fun clear() {
        libass.render?.release()
    }

    fun release() = libass.release()
}

/**
 * Empty while no styled subtitles are selected, so that other films do without a surface and a thread for them.
 *
 * libass draws whenever the film's time changes. A film that stands still would miss a jump, and subtitles that are chosen or loaded
 * meanwhile, so then the layer itself [asks][run] for a picture
 */
@OptIn(UnstableApi::class)
private class AssSubtitleLayer(context: Context, private val player: Player, private val libass: AssHandler) :
    FrameLayout(context), Player.Listener, Runnable {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        player.addListener(this)
        onTracksChanged(player.currentTracks)
    }

    override fun onDetachedFromWindow() {
        player.removeListener(this)
        removeCallbacks(this)
        super.onDetachedFromWindow()
    }

    override fun onTracksChanged(tracks: Tracks) {
        removeCallbacks(this)
        if (tracks.groups.none { it.isSelected && it.getTrackFormat(0).codecs == MimeTypes.TEXT_SSA }) return removeAllViews()
        if (childCount == 0) addSubtitleView()
        post(this)
    }

    /** libass only gives what has changed since its last picture, and a new view has none of that. So its last one has to be empty */
    private fun addSubtitleView() {
        libass.render?.renderFrame(BEFORE_VIDEO.inWholeMilliseconds, AssTexType.BITMAP_ALPHA, libass.videoColorSpace)
        addView(AssSubtitleView(context, libass))
    }

    override fun run() {
        if (!player.isPlaying) libass.videoTimeCallback?.invoke(player.currentPosition * 1000)
        postDelayed(this, PAUSED_RENDER_INTERVAL.inWholeMilliseconds)
    }
}
