package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import ephyra.core.ItemId
import ephyra.core.PlaybackTracks
import ephyra.shared.details.DetailsViewModel
import ephyra.shared.home.HomeSource
import ephyra.shared.home.HomeViewModel
import ephyra.shared.player.Choice
import ephyra.shared.player.PlayerViewModel
import ephyra.shared.player.VideoPlayer
import ephyra.shared.session.SessionViewModel
import ephyra.tv.components.Bar
import ephyra.tv.components.Tab
import ephyra.tv.details.DetailsScreen
import ephyra.tv.home.HomeScreen
import ephyra.tv.later.LaterScreen
import ephyra.tv.player.PlayerScreen
import ephyra.tv.ui.Pages
import kotlinx.serialization.Serializable

/** Where a signed-in user can be. Ids, and not items, because the list of open screens is saved */
@Serializable
sealed interface Destination : NavKey {
    @Serializable data object Home : Destination

    @Serializable data class Details(val item: String) : Destination

    @Serializable data class Player(
        val item: String,
        val version: String? = null,
        val tracks: Tracks? = null,
        val startMs: Long? = null,
    ) : Destination

    /** Until the page that belongs here exists */
    @Serializable data object Later : Destination
}

/** What the user chose to hear and to read, by the server's numbers */
@Serializable
data class Tracks(val audio: Int?, val subtitles: Int?)

/** Creates every screen of a signed-in user with what it needs, and moves between them */
@Composable
fun Screens(user: SessionViewModel, videoPlayer: () -> VideoPlayer, switchUser: () -> Unit, signIn: () -> Unit) {
    val open = rememberNavBackStack(Destination.Home)
    val library = user.session.library

    fun back() = open.removeAt(open.lastIndex)
    fun details(item: ItemId) = open.add(Destination.Details(item))
    fun play(choice: Choice) = open.add(choice.destination())

    /** The pages of the bar all lie on Home, so Back always ends there */
    fun goTo(tab: Tab) {
        while (open.size > 1) back()
        if (tab != Tab.Home) open.add(Destination.Later)
    }

    @Composable
    fun UserBar(current: Tab?, down: FocusRequester, modifier: Modifier) {
        val viewer by user.viewer.collectAsStateWithLifecycle()
        Bar(viewer, current, ::goTo, switchUser, down, modifier)
    }

    Pages(open) {
        entry<Destination.Home> {
            HomeScreen(
                viewModel { HomeViewModel(HomeSource(library)) },
                bar = { down, modifier -> UserBar(Tab.Home, down, modifier) },
                play = { play(Choice(it.id)) },
                open = { details(it.id) },
                signIn,
            )
        }
        entry<Destination.Details> { page ->
            DetailsScreen(
                viewModel { DetailsViewModel(library, page.item) },
                bar = { tab, down, modifier -> UserBar(tab, down, modifier) },
                play = ::play,
                open = ::details,
                signIn,
            )
        }
        entry<Destination.Player> { page ->
            PlayerScreen(
                viewModel { PlayerViewModel(user.session, page.choice(), videoPlayer()) },
                playNext = { open[open.lastIndex] = Destination.Player(it) },
                leave = ::back,
                signIn,
            )
        }
        entry<Destination.Later> { LaterScreen(::back) }
    }
}

private fun Choice.destination() = Destination.Player(
    item,
    version,
    tracks?.let { Tracks(it.audio?.toInt(), it.subtitles?.toInt()) },
    startMs?.toLong(),
)

private fun Destination.Player.choice() = Choice(
    item,
    version,
    tracks?.let { PlaybackTracks(it.audio?.toUInt(), it.subtitles?.toUInt()) },
    startMs?.toULong(),
)
