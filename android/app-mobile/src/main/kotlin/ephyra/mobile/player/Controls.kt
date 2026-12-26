package ephyra.mobile.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.PlaybackTracks
import ephyra.mobile.R
import ephyra.mobile.components.IconButton
import ephyra.mobile.ui.goToSmallWindow
import ephyra.shared.R as Shared
import ephyra.shared.features.player.NowPlaying
import ephyra.shared.features.player.SeekPreview
import ephyra.shared.playback.PlayerStatus
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.theme.Colors
import ephyra.shared.ui.theme.fadeSpec
import kotlin.time.Duration

private val BetweenCorners = 8.dp
private val Dark = Colors.Film.copy(alpha = .7f)
private val Above = Brush.verticalGradient(listOf(Dark, Color.Transparent))
private val Below = Brush.verticalGradient(listOf(Color.Transparent, Dark))

/** All that lies over the film after a tap. Until it is open, which [tracks] tell, there is only the way back. Seeking hides the middle, where the preview is */
@Composable
fun Controls(
    controls: ControlsState,
    now: NowPlaying,
    status: PlayerStatus,
    tracks: PlaybackTracks?,
    preview: SeekPreview?,
    skipInterval: Duration,
    actions: PlayerActions,
) = AnimatedVisibility(controls.shown, enter = fadeIn(fadeSpec()), exit = fadeOut(fadeSpec())) {
    Box(Modifier.fillMaxSize().background(Colors.Film.copy(alpha = .45f))) {
        if (controls.locked) return@Box Unlock(controls)
        TopBar(now.item, actions.leave) { if (tracks != null) CornerButtons(controls) }
        if (tracks == null) return@Box

        if (!controls.seeking) MiddleButtons(controls, now, status, skipInterval, actions.play, Modifier.align(Alignment.Center).offset(y = (-8).dp))
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Below)
                .padding(playerEdges())
                .padding(top = 40.dp, bottom = playerSizes().bottom),
            Arrangement.spacedBy(4.dp),
        ) {
            SeekBar(controls, preview)
            LowButtons(controls, now, tracks)
        }
    }
}

/** At the place of the button that locked it */
@Composable
private fun BoxScope.Unlock(controls: ControlsState) = CornerButton(
    R.drawable.ic_unlock,
    stringResource(R.string.player_unlock),
    controls::unlock,
    Modifier.align(Alignment.TopEnd).padding(playerEdges()).padding(top = playerSizes().top),
)

@Composable
private fun CornerButtons(controls: ControlsState) {
    val small = goToSmallWindow()

    Row(horizontalArrangement = Arrangement.spacedBy(BetweenCorners)) {
        CornerButton(R.drawable.ic_lock, stringResource(R.string.player_lock), controls::lock)
        if (small != null) CornerButton(R.drawable.ic_small_window, stringResource(R.string.player_small_window), small)
    }
}

@Composable
private fun CornerButton(icon: Int, says: String, press: () -> Unit, modifier: Modifier = Modifier) {
    val size = playerSizes().corner
    IconButton(icon, says, press, modifier.offset(x = 10.dp), size.button, size.icon)
}

/** What plays, and the way out of the player. Null when that is not known yet. The [corner] is at the right */
@Composable
fun TopBar(item: Item?, leave: () -> Unit, corner: @Composable () -> Unit = {}) {
    val sizes = playerSizes()
    val side = Modifier.width(sizes.corner.button * 2 + BetweenCorners)

    Row(
        Modifier.fillMaxWidth().background(Above).padding(playerEdges()).padding(top = sizes.top, bottom = 40.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Box(side) {
            IconButton(
                Shared.drawable.ic_back,
                stringResource(Shared.string.back),
                leave,
                Modifier.offset(x = (-10).dp),
                sizes.back.button,
                sizes.back.icon,
            )
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp), Alignment.CenterHorizontally) { if (item != null) Titles(item) }
        Box(side, Alignment.CenterEnd) { corner() }
    }
}

@Composable
private fun Titles(item: Item) {
    val resources = LocalResources.current
    val texts = remember(resources) { ItemFormatter(resources) }
    val episode = texts.episodeNumber(item)
    val detail = if (episode == null) item.year?.toString() else joinParts(episode, item.name)

    Label(texts.title(item), playerSizes().title, Colors.Text, maxLines = 1, Modifier.semantics { heading() })
    if (detail != null) Label(detail, playerSizes().detail, Colors.Secondary, maxLines = 1)
}
