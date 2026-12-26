package ephyra.shared.session

import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.PlaybackTracks
import ephyra.shared.R
import ephyra.shared.features.PlaybackRequest
import ephyra.shared.home.RowTitle
import ephyra.shared.navigation.OpenScreens
import kotlinx.serialization.Serializable

/**
 * Where a signed-in user can be. Ids, and not items, because the list of open screens is saved. An app can have more of them, which
 * the other does not have.
 */
interface Destination : NavKey {
    @Serializable data object Home : Destination

    @Serializable data class Details(val item: String) : Destination

    @Serializable data class Player(
        val item: String,
        val version: String? = null,
        val tracks: Tracks? = null,
        val startMs: Long? = null,
    ) : Destination

    /** All movies, or all shows */
    @Serializable data class Browse(val kind: Kind) : Destination

    /** All of a row of Home: the newest of one kind, or of one [genre] of it */
    @Serializable data class SeeAll(val kind: Kind, val genre: String? = null) : Destination
}

/** The pages that the bar leads to */
enum class Tab(@StringRes val title: Int) {
    Home(R.string.bar_home),
    Movies(R.string.bar_movies),
    Shows(R.string.bar_shows),
}

/** The page of the bar that items of this kind belong to */
fun Kind.tab() = if (this == Kind.MOVIE) Tab.Movies else Tab.Shows

/** What the user chose to hear and to read, by the server's numbers */
@Serializable
data class Tracks(val audio: Int?, val subtitles: Int?)

/** Another title, such as one that is similar. Back then shows a title from its top again, and other pages where the user was */
fun OpenScreens.details(from: Destination, item: ItemId) =
    open(from, Destination.Details(item), startsAgain = from is Destination.Details)

/** A series and its episodes take each other's place, so Back leaves them all at once */
fun OpenScreens.inSeries(from: Destination.Details, item: ItemId) = replace(from, by = Destination.Details(item))

fun OpenScreens.play(from: Destination, request: PlaybackRequest) = open(from, request.destination())

/** The pages of the bar all lie on Home, so Back always ends there */
fun OpenScreens.goTo(from: Destination, tab: Tab) = openOnFirst(
    from,
    when (tab) {
        Tab.Home -> Destination.Home
        Tab.Movies -> Destination.Browse(Kind.MOVIE)
        Tab.Shows -> Destination.Browse(Kind.SERIES)
    },
)

fun RowTitle.OfKind.destination() = Destination.SeeAll(kind, (this as? RowTitle.Genre)?.name)

fun Destination.SeeAll.row() = if (genre == null) RowTitle.Added(kind) else RowTitle.Genre(genre, kind)

fun PlaybackRequest.destination() = Destination.Player(
    itemId,
    versionId,
    tracks?.let { Tracks(it.audio?.toInt(), it.subtitles?.toInt()) },
    startMs?.toLong(),
)

fun Destination.Player.choice() = PlaybackRequest(
    item,
    version,
    tracks?.let { PlaybackTracks(it.audio?.toUInt(), it.subtitles?.toUInt()) },
    startMs?.toULong(),
)
