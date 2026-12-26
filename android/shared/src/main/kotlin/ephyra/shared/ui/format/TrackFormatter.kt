package ephyra.shared.ui.format

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import ephyra.core.AudioTrack
import ephyra.core.SubtitleTrack
import ephyra.core.VideoRange
import ephyra.core.VideoTrack
import ephyra.shared.R
import java.util.Locale

/** Codecs by the names their makers gave them. The same in every language */
private val CODECS = mapOf(
    "h264" to "H.264", "hevc" to "HEVC", "av1" to "AV1", "vp9" to "VP9", "vp8" to "VP8", "vc1" to "VC-1",
    "mpeg2video" to "MPEG-2", "mpeg4" to "MPEG-4",
    "ac3" to "Dolby Digital", "eac3" to "Dolby Digital+", "truehd" to "Dolby TrueHD", "dts" to "DTS",
    "opus" to "Opus", "vorbis" to "Vorbis",
    "subrip" to "SRT", "hdmv_pgs_subtitle" to "PGS", "pgssub" to "PGS", "dvd_subtitle" to "DVD", "dvdsub" to "DVD",
    "webvtt" to "VTT", "mov_text" to "MP4",
)

/** Files may name a language by its English name, which Android does not know: "ger" for "deu" */
private val LANGUAGES = mapOf(
    "alb" to "sqi", "arm" to "hye", "baq" to "eus", "bur" to "mya", "chi" to "zho", "cze" to "ces", "dut" to "nld",
    "fre" to "fra", "geo" to "kat", "ger" to "deu", "gre" to "ell", "ice" to "isl", "mac" to "mkd", "mao" to "mri",
    "may" to "msa", "per" to "fas", "rum" to "ron", "slo" to "slk", "tib" to "bod", "wel" to "cym",
)

/** What the user reads about the tracks of a file, in their language */
class TrackFormatter(private val resources: Resources) {
    private val locale = resources.configuration.locales[0]

    /** Such as "4K HDR10" */
    fun quality(video: VideoTrack) = listOfNotNull(resolution(video), range(video.range)).joinToString(" ")

    /** Such as "4K HEVC HDR10" */
    fun format(video: VideoTrack) = listOfNotNull(resolution(video), codec(video.codec), range(video.range)).joinToString(" ")

    /** Such as "HEVC Main 10" */
    fun codec(video: VideoTrack) = listOfNotNull(codec(video.codec), video.profile).joinToString(" ")

    fun range(range: VideoRange) = when (range) {
        VideoRange.SDR -> null
        VideoRange.HDR10 -> "HDR10"
        VideoRange.HDR10_PLUS -> "HDR10+"
        VideoRange.HLG -> "HLG"
        VideoRange.DOLBY_VISION -> "Dolby Vision"
    }

    /** Such as "English 5.1" */
    fun summary(audio: AudioTrack) = listOfNotNull(language(audio.language), channels(audio)).joinToString(" ")

    /** Such as "English · 5.1" */
    fun label(audio: AudioTrack) = joinParts(language(audio.language), channels(audio), audio.title)

    /** Such as "Dolby Digital+ · 5.1" */
    fun detail(audio: AudioTrack) = joinParts(audioFormat(audio), channels(audio), audio.title)

    /** Such as "English · Forced" */
    fun label(subtitles: SubtitleTrack) = joinParts(language(subtitles.language), forced(subtitles), subtitles.title)

    /** Such as "SRT · External" */
    fun detail(subtitles: SubtitleTrack) =
        joinParts(codec(subtitles.codec), forced(subtitles), external(subtitles), subtitles.title)

    fun language(code: String?): String {
        if (code == null || code == "und") return resources.getString(R.string.track_unknown)
        return Locale.forLanguageTag(LANGUAGES[code] ?: code).getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }
    }

    /** By the width too, because a wide film has fewer lines */
    private fun resolution(video: VideoTrack): String {
        val width = video.width.toInt()
        val height = video.height.toInt()
        return when {
            width > 2600 || height > 1500 -> "4K"
            width > 1920 || height > 1100 -> "1440p"
            width > 1300 || height > 760 -> "1080p"
            width > 1000 || height > 600 -> "720p"
            else -> "${height}p"
        }
    }

    /** The profile says it better, where there is one: "Dolby TrueHD + Dolby Atmos" */
    private fun audioFormat(audio: AudioTrack) = audio.profile?.takeIf { "Dolby" in it || "DTS" in it } ?: codec(audio.codec)

    private fun codec(name: String) = CODECS[name.lowercase()] ?: name.uppercase()

    private fun channels(audio: AudioTrack) = when (val count = audio.channels?.toInt()) {
        null -> null
        1 -> resources.getString(R.string.track_mono)
        2 -> resources.getString(R.string.track_stereo)
        in 6..8 -> "${count - 1}.1"
        else -> resources.getString(R.string.track_channels, count)
    }

    private fun forced(subtitles: SubtitleTrack) = if (subtitles.forced) resources.getString(R.string.track_forced) else null

    private fun external(subtitles: SubtitleTrack) = if (subtitles.external) resources.getString(R.string.track_external) else null
}

@Composable
fun rememberTrackFormatter(): TrackFormatter {
    val resources = LocalResources.current
    return remember(resources) { TrackFormatter(resources) }
}
