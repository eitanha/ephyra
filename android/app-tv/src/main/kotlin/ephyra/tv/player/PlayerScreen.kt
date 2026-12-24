package ephyra.tv.player

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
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
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.isInvisible
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import ephyra.core.Intro
import ephyra.core.ItemId
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.core.UiState
import ephyra.shared.look.Colors
import ephyra.shared.look.Spinner
import ephyra.shared.look.fade
import ephyra.shared.navigation.WhenDone
import ephyra.shared.player.NowPlaying
import ephyra.shared.player.PlayerStatus
import ephyra.shared.player.PlayerViewModel
import ephyra.shared.player.Preview

@Composable
fun PlayerScreen(viewModel: PlayerViewModel, playNext: (ItemId) -> Unit, leave: () -> Unit, signIn: () -> Unit) {
    val state by viewModel.now.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val intro by viewModel.intro.collectAsStateWithLifecycle()
    val actions = PlayerActions(viewModel::select, viewModel::seekingTo, playNext, leave)
    val (now, error) = state

    WhenDone(now?.takeIf { it.ended }) { leave() }
    Box(Modifier.fillMaxSize().background(Colors.Film)) {
        when {
            error != null -> PlayerProblem(now?.item, error, viewModel::tryAgain, leave, signIn)
            now == null -> Spinner(44.dp, Modifier.align(Alignment.Center))
            else -> PlayerContent(viewModel.player, now, status, tracks, preview, intro, actions) { PlayerList(viewModel, now, it, playNext) }
        }
    }
}

/** What the button under the bar opens: the episodes of a series, or the chapters of a movie */
@Composable
private fun PlayerList(viewModel: PlayerViewModel, now: NowPlaying, controls: ControlsState, playNext: (ItemId) -> Unit) =
    Sheet(controls.inList, close = { controls.inList = false }) { remote ->
        val positionMs = remember { controls.positionMs } // As it was when it opened, so that the cards do not change all the time

        if (now.item.seriesId == null) {
            ChaptersList(now, positionMs, controls.lengthMs() ?: 0, remote, controls::playFrom)
        } else {
            val episodes by viewModel.episodes.collectAsStateWithLifecycle(UiState())
            EpisodesList(episodes, now.item, positionMs, remote, viewModel::chooseSeason) {
                if (it == now.item.id) controls.playFrom(null) else playNext(it)
            }
        }
    }

/** What the user can do on the page. [seekingTo] gets where the mark is, and null when it goes away */
class PlayerActions(
    val select: (PlaybackSelection) -> Unit,
    val seekingTo: (Long?) -> Unit,
    val playNext: (ItemId) -> Unit,
    val leave: () -> Unit,
)

/** The film, and over it the controls when they show, or the [list] they open. [tracks] is null until the film is open */
@Composable
fun PlayerContent(
    player: Player,
    now: NowPlaying,
    status: PlayerStatus,
    tracks: PlaybackTracks?,
    preview: Preview?,
    intro: Intro?,
    actions: PlayerActions,
    list: @Composable (ControlsState) -> Unit,
) {
    val length = status.lengthMs ?: now.item.lengthMs?.toLong()
    val open = tracks != null
    val controls = rememberControls(player, open, status, length, intro, actions.seekingTo)
    val next = now.next?.let { { actions.playNext(it.id) } }

    BackHandler(controls.backStays, controls::back)
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { controls.handle(KeyPress(it), open, next) }) {
        Film(player, playing = !status.paused, under = subtitlesUnder(controls))
        if (status.waiting) Spinner(44.dp, Modifier.align(Alignment.Center))
        AnimatedVisibility(status.paused && controls.shown && !controls.seeking && !controls.inList, enter = fadeIn(fade()), exit = fadeOut(fade())) {
            PausedInfo(now.item)
        }
        Controls(controls, now, status, tracks, preview, actions.select, next, actions.leave)
        SkipIntro(controls, Modifier.align(Alignment.BottomEnd))
        list(controls)
    }
}

/** Media3's picture and subtitles. [under] is the part of the height that stays free below the subtitles, and null hides them */
@OptIn(UnstableApi::class)
@Composable
private fun Film(player: Player, playing: Boolean, under: Float?) = AndroidView(
    factory = { context ->
        PlayerView(context).apply {
            useController = false
            this.player = player
        }
    },
    Modifier.fillMaxSize(),
    onRelease = { it.player = null },
    update = {
        it.keepScreenOn = playing // Otherwise the TV starts its screen saver
        it.subtitleView?.isInvisible = under == null
        if (under != null) it.subtitleView?.setBottomPaddingFraction(under)
    },
)

/** Above the controls. While the user seeks, the preview is there, and shows another moment than they do */
@OptIn(UnstableApi::class)
private fun subtitlesUnder(controls: ControlsState) = when {
    controls.seeking -> null
    controls.shown -> .27f
    else -> SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION
}
