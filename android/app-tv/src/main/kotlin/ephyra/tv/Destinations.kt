package ephyra.tv

import androidx.navigation3.runtime.NavKey
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.PlaybackTracks
import ephyra.shared.home.RowTitle
import ephyra.shared.player.Choice
import ephyra.tv.components.Tab
import ephyra.tv.components.tab
import ephyra.tv.ui.OpenScreens
import kotlinx.serialization.Serializable

/** Where a signed-in user can be. Ids, and not items, because the list of open screens is saved */
@Serializable
sealed interface Destination : NavKey {
    @Serializable data object Home : Destination

    /** Each [visit] has its own number, so a page opened again does not remember where the user was in it before */
    @Serializable data class Details(val item: String, val visit: Int) : Destination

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

/** What the user chose to hear and to read, by the server's numbers */
@Serializable
data class Tracks(val audio: Int?, val subtitles: Int?)

/** Another title, such as one that is similar. A Details page that opens one starts again, so Back shows it from its top */
fun OpenScreens.details(from: Destination, item: ItemId) {
    if (from is Destination.Details && from.item == item) return

    val start = if (from is Destination.Details) visit(from.item) else from
    if (start != from) replace(from, by = start)
    open(start, visit(item))
}

/** A series and its episodes take each other's place, so Back leaves them all at once */
fun OpenScreens.inSeries(from: Destination.Details, item: ItemId) {
    if (from.item != item) replace(from, by = visit(item))
}

fun OpenScreens.play(from: Destination, choice: Choice) = open(from, choice.destination())

/** The pages of the bar all lie on Home, so Back always ends there */
fun OpenScreens.goTo(from: Destination, tab: Tab) = goToFirst(
    from,
    when (tab) {
        Tab.Home -> null
        Tab.Movies -> Destination.Browse(Kind.MOVIE)
        Tab.Shows -> Destination.Browse(Kind.SERIES)
    },
)

/** With a number that no other open page has */
private fun OpenScreens.visit(item: ItemId) =
    Destination.Details(item, visit = 1 + (list.filterIsInstance<Destination.Details>().maxOfOrNull { it.visit } ?: 0))

fun RowTitle.OfKind.destination() = Destination.SeeAll(kind, (this as? RowTitle.Genre)?.name)

fun Destination.SeeAll.row() = if (genre == null) RowTitle.Added(kind) else RowTitle.Genre(genre, kind)

fun Choice.destination() = Destination.Player(
    item,
    version,
    tracks?.let { Tracks(it.audio?.toInt(), it.subtitles?.toInt()) },
    startMs?.toLong(),
)

fun Destination.Player.choice() = Choice(
    item,
    version,
    tracks?.let { PlaybackTracks(it.audio?.toUInt(), it.subtitles?.toUInt()) },
    startMs?.toULong(),
)
