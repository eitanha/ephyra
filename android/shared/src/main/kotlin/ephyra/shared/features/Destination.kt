package ephyra.shared.features

import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import ephyra.core.ItemId
import ephyra.core.Kind
import ephyra.core.PlaybackSelection
import ephyra.shared.R
import ephyra.shared.navigation.Navigator
import kotlin.time.Duration
import kotlinx.serialization.Serializable

/**
 * Where a signed-in user can be. Ids, and not items, because the list of open screens is saved. An app can have more of them, which
 * the other does not have.
 */
interface Destination : NavKey {
    @Serializable data object Home : Destination

    @Serializable data class Details(val itemId: String) : Destination

    @Serializable data class Player(
        val itemId: String,
        val versionId: String? = null,
        val tracks: SelectedTracks? = null,
        val start: Duration? = null,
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

/**
 * What the user chose to hear and to read, by the server's numbers. Without an [audio] they did not choose any. Without [subtitles]
 * they turned them off, or did not choose any when [hasChosenSubtitles] is false. Older versions of the app saved it without that
 */
@Serializable
data class SelectedTracks(val audio: Int?, val subtitles: Int?, val hasChosenSubtitles: Boolean = true)

/** Another title, such as one that is similar. Back then shows a title from its top again, and other pages where the user was */
fun Navigator.openDetails(from: Destination, itemId: ItemId) =
    navigate(from, Destination.Details(itemId), shouldResetFrom = from is Destination.Details)

/** A series and its episodes take each other's place, so Back leaves them all at once */
fun Navigator.replaceInSeries(from: Destination.Details, itemId: ItemId) = replace(from, Destination.Details(itemId))

fun Navigator.openPlayer(from: Destination, request: PlaybackRequest) = navigate(from, request.toDestination())

/** The pages of the bar all lie on Home, so Back always ends there */
fun Navigator.openTab(from: Destination, tab: Tab) = navigateFromRoot(
    from,
    when (tab) {
        Tab.Home -> Destination.Home
        Tab.Movies -> Destination.Browse(Kind.MOVIE)
        Tab.Shows -> Destination.Browse(Kind.SERIES)
    },
)

fun HomeRowType.ByKind.toDestination() = Destination.SeeAll(kind, (this as? HomeRowType.Genre)?.name)

fun Destination.SeeAll.toRowType() = if (genre == null) HomeRowType.RecentlyAdded(kind) else HomeRowType.Genre(genre, kind)

fun PlaybackRequest.toDestination() = Destination.Player(
    itemId,
    versionId,
    selections.toSelectedTracks(),
    start,
)

fun Destination.Player.toPlaybackRequest() = PlaybackRequest(
    itemId,
    versionId,
    tracks?.toSelections().orEmpty(),
    start,
)

private fun List<PlaybackSelection>.toSelectedTracks(): SelectedTracks? {
    if (isEmpty()) return null
    val audio = filterIsInstance<PlaybackSelection.Audio>().lastOrNull()
    val subtitles = filterIsInstance<PlaybackSelection.Subtitles>().lastOrNull()
    return SelectedTracks(audio?.v1?.toInt(), subtitles?.v1?.toInt(), hasChosenSubtitles = subtitles != null)
}

private fun SelectedTracks.toSelections() = listOfNotNull(
    audio?.let { PlaybackSelection.Audio(it.toUInt()) },
    PlaybackSelection.Subtitles(subtitles?.toUInt()).takeIf { hasChosenSubtitles },
)
