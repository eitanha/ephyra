package ephyra.tv.player

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.R as Shared
import ephyra.shared.features.player.NowPlaying
import ephyra.shared.features.player.SeekPreview
import ephyra.shared.playback.PlayerStatus
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.theme.Colors
import ephyra.shared.ui.theme.fadeSpec
import ephyra.tv.R
import ephyra.tv.components.IconButton
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.entersFromAbove
import ephyra.tv.ui.startFocus
import kotlin.time.Duration
import kotlin.time.toKotlinDuration

private val Above = Brush.verticalGradient(listOf(Colors.Film.copy(alpha = .7f), Color.Transparent))
private val Below = Brush.verticalGradient(
    0f to Color.Transparent,
    .62f to Colors.Film.copy(alpha = .7f),
    1f to Colors.Film.copy(alpha = .82f),
)

/** The bars at the top and the bottom. They stay on the page while they are hidden, so the remote is never without a place */
@Composable
fun Controls(
    controls: ControlsState,
    now: NowPlaying,
    status: PlayerStatus,
    tracks: PlaybackTracks?,
    preview: SeekPreview?,
    select: (PlaybackSelection) -> Unit,
    next: (() -> Unit)?,
    leave: () -> Unit,
) {
    val shown by animateFloatAsState(if (controls.shown && !controls.inList) 1f else 0f, fadeSpec())

    Column(Modifier.fillMaxSize().graphicsLayer { alpha = shown }, Arrangement.SpaceBetween) {
        TopBar(now.item) {
            RoundButton(Shared.drawable.ic_back, stringResource(Shared.string.back), leave, glass = false, Modifier.focusRequester(controls.exitButton))
        }
        Column(
            Modifier
                .entersFromAbove(controls.playButton)
                .fillMaxWidth()
                .background(Below)
                .padding(start = 40.dp, top = 96.dp, end = 40.dp, bottom = 32.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                PlayButton(
                    plays = !status.isPaused && !controls.seeking,
                    controls::playOrPause,
                    Modifier.focusRequester(controls.playButton).startFocus().seeks(controls),
                )
                SeekBar(controls, status.duration ?: now.item.duration?.toKotlinDuration() ?: Duration.ZERO, preview)
            }
            Row(Modifier.focusProperties { up = controls.playButton }, Arrangement.spacedBy(14.dp)) {
                RoundButton(R.drawable.ic_restart, stringResource(R.string.player_restart), controls::restart)
                if (next != null) RoundButton(Shared.drawable.ic_next, stringResource(Shared.string.player_next), next)
                ListButton(now, open = { controls.inList = true })
                Spacer(Modifier.weight(1f))
                if (tracks != null) TrackButtons(now.version, tracks, select, inMenu = { controls.inMenu = it })
            }
        }
    }
}

@Composable
private fun TopBar(item: Item, exit: @Composable () -> Unit) {
    val resources = LocalResources.current
    val texts = remember(resources) { ItemFormatter(resources) }
    val episode = texts.episodeNumber(item)

    Row(
        Modifier
            .fillMaxWidth()
            .background(Above)
            .padding(start = 40.dp, top = 28.dp, end = 40.dp, bottom = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        exit()
        Column(Modifier.weight(1f).padding(start = 24.dp), Arrangement.spacedBy(2.dp), Alignment.End) {
            Label(texts.title(item), TextStyles.PlayerTitle, Colors.Text, maxLines = 1)
            if (episode != null) Label(joinParts(episode, item.name), TextStyles.PlayerSubtitle, Colors.Secondary, maxLines = 1)
        }
    }
}

/** The episodes of a series, or the chapters of a movie that has any */
@Composable
private fun ListButton(now: NowPlaying, open: () -> Unit) = when {
    now.item.seriesId != null -> PlayerButton(Shared.drawable.ic_episodes, stringResource(Shared.string.details_episodes), open)
    now.chapters.isNotEmpty() -> PlayerButton(Shared.drawable.ic_chapters, stringResource(Shared.string.details_chapters), open)
    else -> Unit
}

@Composable
private fun RoundButton(@DrawableRes icon: Int, name: String, press: () -> Unit, glass: Boolean = true, modifier: Modifier = Modifier) =
    IconButton(icon, name, press, size = 40.dp, glass = glass, modifier = modifier)
