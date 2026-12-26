package ephyra.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import ephyra.core.Intro
import ephyra.core.ItemId
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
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
import ephyra.shared.ui.components.Spinner
import ephyra.shared.ui.theme.Colors
import ephyra.shared.ui.theme.fadeSpec
import kotlin.time.Duration
import kotlin.time.toKotlinDuration

@Composable
fun PlayerScreen(viewModel: PlayerViewModel, playNext: (ItemId) -> Unit, leave: () -> Unit, signIn: () -> Unit) {
    val state by viewModel.nowPlaying.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val preview by viewModel.seekPreview.preview.collectAsStateWithLifecycle()
    val intro by viewModel.intro.collectAsStateWithLifecycle()
    val actions = PlayerActions(viewModel::select, viewModel.seekPreview::updatePosition, playNext, leave)
    val (now, error) = state

    NavigationEffect(now?.takeIf { it.hasEnded }) { leave() }
    Box(Modifier.fillMaxSize().background(Colors.Film)) {
        when {
            error != null -> PlayerProblem(now?.item, error, viewModel::retry, leave, signIn)
            now == null -> Spinner(44.dp, Modifier.align(Alignment.Center))
            else -> PlayerContent(viewModel.player, viewModel.assSubtitles, now, status, tracks, preview, intro, actions) { PlayerList(viewModel, now, it, playNext) }
        }
    }
}

/** What the button under the bar opens: the episodes of a series, or the chapters of a movie */
@Composable
private fun PlayerList(viewModel: PlayerViewModel, now: NowPlaying, controls: ControlsState, playNext: (ItemId) -> Unit) =
    Sheet(controls.inList, close = { controls.inList = false }) { remote ->
        val position = remember { controls.position } // As it was when it opened, so that the cards do not change all the time

        if (now.item.seriesId == null) {
            ChaptersList(now, position, controls.length() ?: Duration.ZERO, remote, controls::playFrom)
        } else {
            val episodes by viewModel.episodePicker.episodes.collectAsStateWithLifecycle(UiState())
            EpisodesList(episodes, now.item, position, remote, viewModel.episodePicker::selectSeason) {
                if (it == now.item.id) controls.playFrom(null) else playNext(it)
            }
        }
    }

/** What the user can do on the page. [seekingTo] gets where the mark is, and null when it goes away */
class PlayerActions(
    val select: (PlaybackSelection) -> Unit,
    val seekingTo: (Duration?) -> Unit,
    val playNext: (ItemId) -> Unit,
    val leave: () -> Unit,
)

/** The film, and over it the controls when they show, or the [list] they open. [tracks] is null until the film is open */
@Composable
fun PlayerContent(
    player: Player,
    assSubtitles: AssSubtitles,
    now: NowPlaying,
    status: PlayerStatus,
    tracks: PlaybackTracks?,
    preview: SeekPreview?,
    intro: Intro?,
    actions: PlayerActions,
    list: @Composable (ControlsState) -> Unit,
) {
    val length = status.duration ?: now.item.duration?.toKotlinDuration()
    val open = tracks != null
    val controls = rememberControls(player, open, status, length, intro, actions.seekingTo)
    val next = now.next?.let { { actions.playNext(it.id) } }

    BackHandler(controls.backStays, controls::back)
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { controls.handle(KeyPress(it), open, next) }) {
        VideoSurface(player, assSubtitles, isPlaying = !status.isPaused, controls.seeking, Modifier.fillMaxSize())
        TextSubtitles(player, subtitleRoom(controls), Modifier.fillMaxSize().zIndex(1f)) // Over what darkens the film behind the controls
        if (status.isBuffering) Spinner(44.dp, Modifier.align(Alignment.Center))
        AnimatedVisibility(status.isPaused && controls.shown && !controls.seeking && !controls.inList, enter = fadeIn(fadeSpec()), exit = fadeOut(fadeSpec())) {
            PausedInfo(now.item)
        }
        Controls(controls, now, status, tracks, preview, actions.select, next, actions.leave)
        SkipIntro(controls, Modifier.align(Alignment.BottomEnd))
        list(controls)
    }
}

/** The controls reach this far up with their bar. While the list is open they are hidden */
private fun subtitleRoom(controls: ControlsState) = SubtitleArea(146.dp, areControlsVisible = controls.shown && !controls.inList, controls.seeking)
