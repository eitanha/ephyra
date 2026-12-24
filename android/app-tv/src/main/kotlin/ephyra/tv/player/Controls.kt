package ephyra.tv.player

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.MediaVersion
import ephyra.core.PlaybackTracks
import ephyra.shared.player.NowPlaying
import ephyra.shared.player.PlayerStatus
import ephyra.shared.player.Preview
import ephyra.tv.R
import ephyra.tv.components.AudioMenu
import ephyra.tv.components.IconButton
import ephyra.tv.components.ItemTexts
import ephyra.tv.components.SubtitlesMenu
import ephyra.tv.components.glass
import ephyra.tv.components.line
import ephyra.tv.components.pill
import ephyra.tv.components.trackTexts
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Icon
import ephyra.tv.ui.Label
import ephyra.tv.ui.MOVE
import ephyra.tv.ui.Move
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.rememberParts
import ephyra.tv.ui.startFocus

private val Dark = Colors.Film.copy(alpha = .7f)

/** The bars at the top and the bottom. They stay on the page while they are hidden, so the remote is never without a place */
@Composable
fun Controls(
    controls: ControlsState,
    now: NowPlaying,
    status: PlayerStatus,
    tracks: PlaybackTracks?,
    preview: Preview?,
    select: (PlaybackTracks) -> Unit,
    next: (() -> Unit)?,
    leave: () -> Unit,
) {
    val shown by animateFloatAsState(if (controls.shown) 1f else 0f, tween(MOVE, easing = Move))
    val parts = rememberParts(first = 1)

    with(parts) {
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = shown }, Arrangement.SpaceBetween) {
            TopBar(now.item, controls::restart, next, leave, Modifier.part(0))
            Column(
                Modifier
                    .part(1)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Dark)))
                    .padding(start = 40.dp, top = 96.dp, end = 40.dp, bottom = 32.dp),
                Arrangement.spacedBy(16.dp),
            ) {
                SeekBar(controls, status.lengthMs ?: now.item.lengthMs?.toLong() ?: 0, preview)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlayButton(plays = !status.paused && !controls.seeking, controls::playOrPause, Modifier.focusRequester(controls.playButton).startFocus())
                    Spacer(Modifier.weight(1f))
                    if (tracks != null) TrackButtons(now.version, tracks, select, inMenu = { controls.inMenu = it })
                }
            }
        }
    }
}

@Composable
private fun TopBar(item: Item, restart: () -> Unit, next: (() -> Unit)?, leave: () -> Unit, modifier: Modifier) {
    val resources = LocalResources.current
    val texts = remember(resources) { ItemTexts(resources) }
    val episode = texts.episode(item)
    val parts = rememberParts()

    Row(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Dark, Color.Transparent)))
            .padding(start = 40.dp, top = 28.dp, end = 40.dp, bottom = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        with(parts) {
            Row(Modifier.parts(), Arrangement.spacedBy(12.dp)) {
                BarButton(R.drawable.ic_back, stringResource(R.string.back), leave, Modifier.part(0).padding(end = 8.dp))
                BarButton(R.drawable.ic_restart, stringResource(R.string.player_restart), restart, Modifier.part(1))
                if (next != null) BarButton(R.drawable.ic_next, stringResource(R.string.player_next), next, Modifier.part(2))
            }
        }
        Column(Modifier.weight(1f).padding(start = 24.dp), Arrangement.spacedBy(2.dp), Alignment.End) {
            Label(texts.title(item), TextStyles.PlayerTitle, Colors.Text, lines = 1)
            if (episode != null) Label(line(episode, item.name), TextStyles.PlayerSubtitle, Colors.Secondary, lines = 1)
        }
    }
}

@Composable
private fun BarButton(@DrawableRes icon: Int, name: String, press: () -> Unit, modifier: Modifier) =
    IconButton(icon, name, press, size = 40.dp, glass = false, modifier = modifier)

@Composable
private fun PlayButton(plays: Boolean, press: () -> Unit, modifier: Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val name = stringResource(if (plays) R.string.player_pause else R.string.play)

    Box(
        modifier
            .graphicsLayer {
                scaleX = if (focused) 1.08f else 1f
                scaleY = scaleX
            }
            .size(44.dp)
            .drawBehind {
                if (focused) drawCircle(Colors.FocusHalo, radius = size.minDimension / 2 + 2.dp.toPx())
                drawCircle(Colors.Primary)
            }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .semantics { contentDescription = name },
        Alignment.Center,
    ) {
        Icon(if (plays) R.drawable.ic_player_pause else R.drawable.ic_player_play, Colors.OnPrimary)
    }
}

@Composable
private fun TrackButtons(version: MediaVersion, tracks: PlaybackTracks, select: (PlaybackTracks) -> Unit, inMenu: (Boolean) -> Unit) {
    val texts = trackTexts()
    val audio = version.audio.find { it.index == tracks.audio }
    val subtitles = version.subtitles.find { it.index == tracks.subtitles }
    val off = stringResource(R.string.track_off)

    if (version.audio.isNotEmpty()) {
        TrackButton(R.drawable.ic_audio, stringResource(R.string.track_audio), texts.language(audio?.language), inMenu) { close ->
            AudioMenu(version, tracks, select, close, short = true)
        }
    }
    if (version.subtitles.isNotEmpty()) {
        val value = subtitles?.let { texts.language(it.language) } ?: off
        TrackButton(R.drawable.ic_subtitles, stringResource(R.string.track_subtitles), value, inMenu) { close ->
            SubtitlesMenu(version, tracks, select, close, short = true)
        }
    }
}

/** Shows what is chosen, and opens the menu to change it */
@Composable
private fun TrackButton(
    @DrawableRes icon: Int,
    name: String,
    value: String,
    inMenu: (Boolean) -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    var opened by remember { mutableStateOf(false) }
    val color = if (focused && !opened) Colors.OnPrimary else Colors.OnGlass

    fun open(now: Boolean) {
        opened = now
        inMenu(now)
    }

    Box {
        Row(
            Modifier
                .height(40.dp)
                .drawBehind { if (focused && !opened) pill(Colors.Primary) else glass(on = opened) }
                .clickable(remote, indication = null, role = Role.Button) { open(true) }
                .semantics { contentDescription = name }
                .padding(horizontal = 18.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Icon(icon, color)
            Label(value, TextStyles.PlayerButton, color, lines = 1)
            Icon(R.drawable.ic_open, color)
        }
        if (opened) menu { open(false) }
    }
}
