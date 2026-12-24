package ephyra.tv.player

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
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
import ephyra.tv.ui.Colors
import ephyra.tv.ui.WhenDone

@Composable
fun PlayerScreen(viewModel: PlayerViewModel, playNext: (ItemId) -> Unit, leave: () -> Unit, signIn: () -> Unit) {
    val state by viewModel.now.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val (now, error) = state

    WhenDone(now?.takeIf { it.ended }) { leave() }
    Box(Modifier.fillMaxSize().background(Colors.Film)) {
        when {
            error != null -> PlayerProblem(now?.item, error, viewModel::tryAgain, leave, signIn)
            now == null -> Spinner(Modifier.align(Alignment.Center))
            else -> PlayerContent(viewModel.player, now, status, tracks, viewModel::select, playNext, leave)
        }
    }
}

/** The film, and over it the controls when they show. [tracks] is null until the film is open */
@Composable
fun PlayerContent(
    player: Player,
    now: NowPlaying,
    status: PlayerStatus,
    tracks: PlaybackTracks?,
    select: (PlaybackTracks) -> Unit,
    playNext: (ItemId) -> Unit,
    leave: () -> Unit,
) {
    val controls = rememberControls(player, status, lengthMs = status.lengthMs ?: now.item.lengthMs?.toLong())
    val next = now.next?.let { { playNext(it.id) } }

    BackHandler(controls.backStays(status.paused), controls::back)
    Box(Modifier.fillMaxSize().onPreviewKeyEvent { controls.key(it, next) }) {
        Film(player, playing = !status.paused, under = subtitlesUnder(controls))
        if (status.waiting) Spinner(Modifier.align(Alignment.Center))
        if (status.paused && !controls.seeking) PausedInfo(now.item)
        Controls(controls, now, status, tracks, select, next, leave)
    }
}

/** Media3's picture and subtitles. [under] is the part of the height that stays free below the subtitles */
@OptIn(UnstableApi::class)
@Composable
private fun Film(player: Player, playing: Boolean, under: Float) = AndroidView(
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
        it.subtitleView?.setBottomPaddingFraction(under)
    },
)

/** Above the controls, and above the time over the bar while the user seeks */
@OptIn(UnstableApi::class)
private fun subtitlesUnder(controls: ControlsState) = when {
    controls.seeking -> .3f
    controls.shown -> .24f
    else -> SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION
}
