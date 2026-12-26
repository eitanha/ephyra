package ephyra.shared.playback

import android.media.MediaCodecInfo.CodecProfileLevel
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil.DecoderQueryException
import ephyra.core.AudioCodec
import ephyra.core.AudioSupport
import ephyra.core.VideoCodec
import ephyra.core.VideoSupport
import ephyra.shared.core.Log

/** What this device decodes itself. Asking Android takes a moment, so it is asked once */
@OptIn(UnstableApi::class)
internal class DecoderCapabilities {
    val video = VideoTypes.mapNotNull { (codec, type) -> video(codec, type) }
    val audio = AudioTypes.mapNotNull { (codec, type) -> audio(codec, type) } + AudioSupport(AudioCodec.PCM, 8u)
    val supportsDolbyVision = findDecoder(MimeTypes.VIDEO_DOLBY_VISION) != null

    private fun video(codec: VideoCodec, type: String): VideoSupport? {
        val decoder = findDecoder(type) ?: return null
        val sizes = decoder.capabilities?.videoCapabilities ?: return null
        val levels = decoder.profileLevels

        // Without a chip for it, the processor has to do it, which is too slow for 4K
        val (width, height) = if (decoder.hardwareAccelerated) sizes.supportedWidths.upper to sizes.supportedHeights.upper else 1920 to 1088
        return VideoSupport(
            codec = codec,
            level = levels.mapNotNull { level(codec, it.level) }.maxOrNull()?.toUInt(),
            width = width.toUInt(),
            height = height.toUInt(),
            tenBit = levels.any { it.profile in TenBitProfiles[codec].orEmpty() },
        )
    }

    private fun audio(codec: AudioCodec, type: String): AudioSupport? {
        val decoder = findDecoder(type) ?: return null
        val channels = decoder.capabilities?.audioCapabilities?.maxInputChannelCount ?: 2
        return AudioSupport(codec, channels.toUInt())
    }

    /** The one ExoPlayer would take, or null */
    private fun findDecoder(type: String): MediaCodecInfo? = try {
        val decoders = MediaCodecUtil.getDecoderInfos(type, false, false)
        decoders.find { it.hardwareAccelerated } ?: decoders.firstOrNull()
    } catch (error: DecoderQueryException) {
        Log.warn("player", "cannot ask for decoders of $type: $error")
        null
    }

    /** Ten times the level, such as 51 for 5.1. Android gives each codec's levels a bit, the lowest first */
    private fun level(codec: VideoCodec, bit: Int): Int? {
        val bitIndex = bit.countTrailingZeroBits()
        return when (codec) {
            VideoCodec.H264 -> H264Levels.getOrNull(bitIndex)
            VideoCodec.HEVC -> HevcLevels.getOrNull(bitIndex / 2) // Each has two, for less and for more data
            VideoCodec.AV1 -> 20 + bitIndex / 4 * 10 + bitIndex % 4
            else -> null
        }
    }

    private companion object {
        val H264Levels = listOf(10, 10, 11, 12, 13, 20, 21, 22, 30, 31, 32, 40, 41, 42, 50, 51, 52, 60, 61, 62)
        val HevcLevels = listOf(10, 20, 21, 30, 31, 40, 41, 50, 51, 52, 60, 61, 62)

        val VideoTypes = listOf(
            VideoCodec.H264 to MimeTypes.VIDEO_H264,
            VideoCodec.HEVC to MimeTypes.VIDEO_H265,
            VideoCodec.AV1 to MimeTypes.VIDEO_AV1,
            VideoCodec.VP9 to MimeTypes.VIDEO_VP9,
            VideoCodec.VP8 to MimeTypes.VIDEO_VP8,
            VideoCodec.MPEG2 to MimeTypes.VIDEO_MPEG2,
        )

        val AudioTypes = listOf(
            AudioCodec.AAC to MimeTypes.AUDIO_AAC,
            AudioCodec.EAC3 to MimeTypes.AUDIO_E_AC3,
            AudioCodec.AC3 to MimeTypes.AUDIO_AC3,
            AudioCodec.TRUE_HD to MimeTypes.AUDIO_TRUEHD,
            AudioCodec.DTS_HD to MimeTypes.AUDIO_DTS_HD,
            AudioCodec.DTS to MimeTypes.AUDIO_DTS,
            AudioCodec.FLAC to MimeTypes.AUDIO_FLAC,
            AudioCodec.OPUS to MimeTypes.AUDIO_OPUS,
            AudioCodec.VORBIS to MimeTypes.AUDIO_VORBIS,
            AudioCodec.MP3 to MimeTypes.AUDIO_MPEG,
            AudioCodec.MP2 to MimeTypes.AUDIO_MPEG_L2,
            AudioCodec.ALAC to MimeTypes.AUDIO_ALAC,
        )

        val TenBitProfiles = mapOf(
            VideoCodec.H264 to setOf(CodecProfileLevel.AVCProfileHigh10),
            VideoCodec.HEVC to setOf(
                CodecProfileLevel.HEVCProfileMain10,
                CodecProfileLevel.HEVCProfileMain10HDR10,
                CodecProfileLevel.HEVCProfileMain10HDR10Plus,
            ),
            VideoCodec.AV1 to setOf(
                CodecProfileLevel.AV1ProfileMain10,
                CodecProfileLevel.AV1ProfileMain10HDR10,
                CodecProfileLevel.AV1ProfileMain10HDR10Plus,
            ),
            VideoCodec.VP9 to setOf(
                CodecProfileLevel.VP9Profile2,
                CodecProfileLevel.VP9Profile2HDR,
                CodecProfileLevel.VP9Profile2HDR10Plus,
            ),
        )
    }
}
