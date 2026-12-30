package ephyra.mobile.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import ephyra.core.Intro
import ephyra.core.ItemId
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.mobile.R
import ephyra.mobile.ui.isInSmallWindow
import ephyra.shared.R as Shared
import ephyra.shared.features.UiState
import ephyra.shared.features.player.NowPlaying
import ephyra.shared.features.player.PlayerViewModel
import ephyra.shared.features.player.SeekPreview
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.playback.PlayerStatus
import ephyra.shared.playback.VideoSurface
import ephyra.shared.playback.subtitles.AssSubtitles
import ephyra.shared.playback.subtitles.SubtitleArea
import ephyra.shared.playback.subtitles.TextSubtitles
import ephyra.shared.storage.Settings
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Spinner
import ephyra.shared.ui.theme.Colors
import kotlin.time.Duration
import kotlin.time.toKotlinDuration

/** Plays something, and then the next episode if the [settings] say so. [play] plays another one in its place. [leaves] while it fades out */
@Composable
fun PlayerScreen(viewModel: PlayerViewModel, settings: Settings, leaves: Boolean, play: (ItemId) -> Unit, leave: () -> Unit, signIn: () -> Unit) {
    val state by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val preview by viewModel.seekPreview.preview.collectAsStateWithLifecycle()
    val intro by viewModel.intro.collectAsStateWithLifecycle()
    var declined by rememberSaveable { mutableStateOf(false) }
    val playsNext = settings.isAutoplayEnabled && !declined
    val actions = PlayerActions(viewModel::select, viewModel.seekPreview::updatePosition, play, declineNext = { declined = true }, leave)
    val (now, error) = state
    val next = now?.next?.takeIf { playsNext }
    val small = isInSmallWindow()

    // A small window has no room for the page behind the player, so it keeps the end of the film
    NavigationEffect(now?.takeIf { it.hasEnded && (next != null || !small) }) { if (next != null) play(next.id) else leave() }
    SmallWindow(viewModel.player, plays = !leaves && error == null && now?.hasEnded == false && !status.isPaused, settings.skipInterval)
    Box(Modifier.fillMaxSize().background(Colors.Film)) {
        when {
            error != null && small -> Icon(Shared.drawable.ic_problem, Colors.Detail, Modifier.align(Alignment.Center).size(32.dp))
            error != null -> PlayerProblem(now?.item, error, viewModel::retry, leave, signIn)
            now == null -> Loading(leave)
            else -> PlayerContent(viewModel.player, viewModel.assSubtitles, now, status, tracks, preview, intro, settings.skipInterval, playsNext, actions) { controls ->
                PlayerList(viewModel, now, controls, play)
            }
        }
    }
}

@Composable
private fun Loading(leave: () -> Unit) = Box(Modifier.fillMaxSize()) {
    Spinner(playerSizes().play.icon, Modifier.align(Alignment.Center))
    TopBar(item = null, leave)
}

/** What the button under the bar opens: the episodes of a series, or the chapters of a movie */
@Composable
private fun PlayerList(viewModel: PlayerViewModel, now: NowPlaying, controls: ControlsState, play: (ItemId) -> Unit) {
    if (now.item.seriesId == null) {
        ChaptersList(now, controls)
    } else {
        val episodes by viewModel.episodePicker.episodes.collectAsStateWithLifecycle(UiState())
        EpisodesList(episodes, now.item, controls, viewModel.episodePicker::selectSeason, play)
    }
}

/** What the user can do on the page. [seekingTo] gets where the mark is, and null when it goes away */
class PlayerActions(
    val select: (PlaybackSelection) -> Unit,
    val seekingTo: (Duration?) -> Unit,
    val play: (ItemId) -> Unit,
    val declineNext: () -> Unit,
    val leave: () -> Unit,
)

/** The film, and over it the controls when they show, and the panels they open. [tracks] is null until the film is open */
@Composable
private fun PlayerContent(
    player: Player,
    assSubtitles: AssSubtitles,
    now: NowPlaying,
    status: PlayerStatus,
    tracks: PlaybackTracks?,
    preview: SeekPreview?,
    intro: Intro?,
    skipInterval: Duration,
    playsNext: Boolean,
    actions: PlayerActions,
    list: @Composable (ControlsState) -> Unit,
) {
    val length = status.duration ?: now.item.duration?.toKotlinDuration()
    val controls = rememberControls(player, open = tracks != null, status, length, intro, actions.seekingTo)
    val gestures = rememberGestures(player, controls)
    val name = stringResource(R.string.player_controls)
    val small = isInSmallWindow()

    BackHandler(controls.backStays, controls::back)
    Box(Modifier.fillMaxSize()) {
        VideoSurface(player, assSubtitles, isPlaying = !status.isPaused && !now.hasEnded, controls.seeking, Modifier.fillMaxSize())
        Spacer(
            Modifier
                .fillMaxSize()
                .gestures(controls, gestures, open = tracks != null, skipInterval)
                .semantics {
                    contentDescription = name
                    onClick { controls.showOrHide(); true }
                },
        )
        if (status.isBuffering && !now.hasEnded) Spinner(playerSizes().play.icon, Modifier.align(Alignment.Center))
        if (!small) {
            GestureSigns(gestures, skipInterval)
            Controls(controls, now, status, tracks, preview, skipInterval, actions)
        }
        // Over what darkens the film behind the controls, and under Skip intro, the next episode and the panels
        TextSubtitles(player, subtitleRoom(controls, small), Modifier.fillMaxSize())
        if (!small) {
            OverTheEnd(controls, now.next.takeIf { playsNext }, actions, Modifier.align(Alignment.BottomEnd))
            if (tracks != null) PlayerPanels(controls, now.version, tracks, actions.select) { list(controls) }
        }
    }
}

/** Neither a locked screen nor a [small] window has controls at the bottom */
@Composable
private fun subtitleRoom(controls: ControlsState, small: Boolean) =
    SubtitleArea(playerSizes().high, areControlsVisible = controls.shown && !controls.locked && !small, controls.seeking, small)
