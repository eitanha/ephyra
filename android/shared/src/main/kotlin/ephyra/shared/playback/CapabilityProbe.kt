package ephyra.shared.playback

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.Display.HdrCapabilities
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioCapabilities
import ephyra.core.AudioCodec
import ephyra.core.AudioSupport
import ephyra.core.MediaContainer
import ephyra.core.PlayerCapabilities
import ephyra.core.SubtitleFormat
import ephyra.core.VideoRange

/** Says what ExoPlayer can play right now, on this device and on what is connected to it */
@OptIn(UnstableApi::class)
class CapabilityProbe(private val context: Context) {
    /** Never changes while the app runs */
    private val decoders by lazy(::DecoderCapabilities)

    /**
     * Not MPEG-TS, although ExoPlayer plays most of it. It cannot open the kind that Blu-rays and camcorders write, and the server
     * has one name for both. So the server puts all of it in another container, without encoding it again
     */
    fun capabilities() = PlayerCapabilities(
        containers = MediaContainer.entries - MediaContainer.MPEG_TS,
        video = decoders.video,
        audio = audio(),
        ranges = ranges(),
        subtitles = SubtitleFormat.entries,
    )

    /** What a sound system decodes comes first: only that way does it get more than two channels from most TVs */
    private fun audio(): List<AudioSupport> {
        val connectedDevice = AudioCapabilities.getCapabilities(context, AudioAttributes.DEFAULT, null, emptyList())
        val passthrough = Encodings.filterKeys(connectedDevice::supportsEncoding).values.map { AudioSupport(it, MAX_CHANNELS) }
        return (passthrough + decoders.audio).distinctBy { it.codec }
    }

    private fun ranges(): List<VideoRange> {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val types = hdrTypes(display)
        return VideoRange.entries.filter { range ->
            when (range) {
                VideoRange.SDR -> true
                VideoRange.HDR10 -> HdrCapabilities.HDR_TYPE_HDR10 in types
                VideoRange.HDR10_PLUS -> HdrCapabilities.HDR_TYPE_HDR10_PLUS in types
                VideoRange.HLG -> HdrCapabilities.HDR_TYPE_HLG in types
                VideoRange.DOLBY_VISION -> HdrCapabilities.HDR_TYPE_DOLBY_VISION in types && decoders.supportsDolbyVision
            }
        }
    }

    @Suppress("DEPRECATION") // Only Android 14 and newer have the other one
    private fun hdrTypes(display: Display): IntArray =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) display.mode.supportedHdrTypes
        else display.hdrCapabilities?.supportedHdrTypes ?: IntArray(0)

    private companion object {
        const val MAX_CHANNELS = 8u

        val Encodings = mapOf(
            C.ENCODING_E_AC3 to AudioCodec.EAC3,
            C.ENCODING_AC3 to AudioCodec.AC3,
            C.ENCODING_DOLBY_TRUEHD to AudioCodec.TRUE_HD,
            C.ENCODING_DTS_HD to AudioCodec.DTS_HD,
            C.ENCODING_DTS to AudioCodec.DTS,
        )
    }
}
