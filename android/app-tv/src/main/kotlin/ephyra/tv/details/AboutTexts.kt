package ephyra.tv.details

import android.content.res.Resources
import ephyra.core.Airing
import ephyra.core.Details
import ephyra.core.Item
import ephyra.core.Kind
import ephyra.core.MediaVersion
import ephyra.core.PersonJob
import ephyra.core.VideoTrack
import ephyra.tv.R
import ephyra.tv.components.TrackTexts
import ephyra.tv.components.line
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** One thing that is known about an item, such as "Directed by" and who did */
data class Fact(val name: String, val value: String)

/** How many of a list the page shows, such as of the tags */
private const val MANY = 4

/** What About and the Video panel say, in the user's language. What the server does not know is left out */
class AboutTexts(private val resources: Resources) {
    private val locale = resources.configuration.locales[0]
    private val numbers = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
    private val percent = NumberFormat.getPercentInstance(locale)

    fun facts(details: Details, version: MediaVersion?): List<Fact> = when (details.item.kind) {
        Kind.SERIES -> series(details)
        Kind.EPISODE -> episode(details, version)
        else -> movie(details, version)
    }

    fun video(video: VideoTrack, texts: TrackTexts): List<Fact> = listOfNotNull(
        fact(R.string.video_resolution, resources.getString(R.string.video_size, video.width.toInt(), video.height.toInt())),
        fact(R.string.video_codec, texts.codec(video)),
        fact(R.string.video_range, texts.range(video.range) ?: "SDR"),
        fact(R.string.video_frame_rate, video.frameRate?.let(::frameRate)),
        fact(R.string.video_bitrate, video.bitrate?.let(::bitrate)),
        fact(R.string.video_aspect_ratio, video.aspectRatio),
    )

    /** Such as "MKV · 14.2 GB · 16.4 Mbps" */
    fun file(version: MediaVersion) = line(
        version.container?.uppercase(),
        version.size?.let(::size),
        version.bitrate?.let(::bitrate),
    )

    fun day(day: String?): String? {
        val date = try {
            LocalDate.parse(day ?: return null)
        } catch (_: DateTimeParseException) {
            return null
        }
        return date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
    }

    private fun movie(details: Details, version: MediaVersion?) = listOfNotNull(
        people(R.string.about_directed, details, PersonJob.DIRECTOR),
        people(R.string.about_written, details, PersonJob.WRITER),
        many(R.string.about_studios, details.studios),
        fact(R.string.about_released, day(details.released)),
        many(R.string.about_genres, details.item.genres),
        many(R.string.about_tags, details.tags),
        critics(details),
        fact(R.string.about_file, version?.let(::file)),
        fact(R.string.about_added, day(details.added)),
    )

    private fun series(details: Details) = listOfNotNull(
        people(R.string.about_created, details, PersonJob.CREATOR),
        many(R.string.about_network, details.studios),
        fact(R.string.about_first_aired, day(details.released)),
        fact(R.string.about_status, details.airing?.let(::airing)),
        fact(R.string.about_seasons, seasons(details)),
        many(R.string.about_genres, details.item.genres),
        many(R.string.about_tags, details.tags),
        critics(details),
        fact(R.string.about_added, day(details.added)),
    )

    private fun episode(details: Details, version: MediaVersion?) = listOfNotNull(
        people(R.string.about_directed, details, PersonJob.DIRECTOR),
        people(R.string.about_written, details, PersonJob.WRITER),
        fact(R.string.about_aired, day(details.released)),
        fact(R.string.about_series, seriesOf(details.item)),
        fact(R.string.about_file, version?.let(::file)),
        fact(R.string.about_added, day(details.added)),
    )

    private fun people(name: Int, details: Details, job: PersonJob) =
        many(name, details.people.filter { job in it.jobs }.map { it.name })

    private fun critics(details: Details) = fact(R.string.about_critics, details.critics?.let { percent.format(it / 100) })

    private fun airing(airing: Airing) = when (airing) {
        is Airing.Continuing -> resources.getString(R.string.about_continuing)
        is Airing.Ended -> line(resources.getString(R.string.about_ended), day(airing.on))
    }

    private fun seasons(details: Details) = line(
        details.item.seasons?.toInt()?.let { resources.getQuantityString(R.plurals.item_seasons, it, it) },
        details.episodes?.toInt()?.let { resources.getQuantityString(R.plurals.item_episodes, it, it) },
    )

    private fun seriesOf(episode: Item) =
        line(episode.series, episode.season?.toInt()?.let { resources.getString(R.string.about_season, it) })

    private fun frameRate(rate: Float): String {
        val exact = NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 3 }
        return resources.getString(R.string.video_fps, exact.format(rate))
    }

    private fun bitrate(bits: UInt) = resources.getString(R.string.video_mbps, numbers.format(bits.toLong() / 1e6))

    private fun size(bytes: ULong): String {
        val gigabytes = bytes.toLong() / 1e9
        return when {
            gigabytes >= 1 -> resources.getString(R.string.file_gb, numbers.format(gigabytes))
            else -> resources.getString(R.string.file_mb, numbers.format((gigabytes * 1000).roundToInt()))
        }
    }

    private fun many(name: Int, values: List<String>) = fact(name, values.take(MANY).joinToString())

    private fun fact(name: Int, value: String?) = value?.ifEmpty { null }?.let { Fact(resources.getString(name), it) }
}
