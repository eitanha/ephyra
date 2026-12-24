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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.isInvisible
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import ephyra.core.ItemId
import ephyra.core.PlaybackTracks
import ephyra.shared.player.NowPlaying
import ephyra.shared.player.PlayerStatus
import ephyra.shared.player.PlayerViewModel
import ephyra.shared.player.Preview
import ephyra.tv.ui.Colors
import ephyra.tv.ui.WhenDone
import ephyra.tv.ui.fade

@Composable
fun PlayerScreen(viewModel: PlayerViewModel, playNext: (ItemId) -> Unit, leave: () -> Unit, signIn: () -> Unit) {
    val state by viewModel.now.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val actions = PlayerActions(viewModel::select, viewModel::seekingTo, playNext, leave)
    val (now, error) = state

    WhenDone(now?.takeIf { it.ended }) { leave() }
    Box(Modifier.fillMaxSize().background(Colors.Film)) {
        when {
            error != null -> PlayerProblem(now?.item, error, viewModel::tryAgain, leave, signIn)
            now == null -> Spinner(Modifier.align(Alignment.Center))
            else -> PlayerContent(viewModel.player, now, status, tracks, preview, actions)
        }
    }
}

/** What the user can do on the page. [seekingTo] gets where the mark is, and null when it goes away */
class PlayerActions(
    val select: (PlaybackTracks) -> Unit,
    val seekingTo: (Long?) -> Unit,
    val playNext: (ItemId) -> Unit,
    val leave: () -> Unit,
)

/** The film, and over it the controls when they show. [tracks] is null until the film is open */
@Composable
fun PlayerContent(
    player: Player,
    now: NowPlaying,
    status: PlayerStatus,
    tracks: PlaybackTracks?,
    preview: Preview?,
    actions: PlayerActions,
) {
    val controls = rememberControls(player, status, lengthMs = status.lengthMs ?: now.item.lengthMs?.toLong(), actions.seekingTo)
    val next = now.next?.let { { actions.playNext(it.id) } }

    BackHandler(controls.backStays, controls::back)
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { controls.key(it, next) }) {
        Film(player, playing = !status.paused, under = subtitlesUnder(controls))
        if (status.waiting) Spinner(Modifier.align(Alignment.Center))
        AnimatedVisibility(status.paused && controls.shown && !controls.seeking, enter = fadeIn(fade()), exit = fadeOut(fade())) {
            PausedInfo(now.item)
        }
        Controls(controls, now, status, tracks, preview, actions.select, next, actions.leave)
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
