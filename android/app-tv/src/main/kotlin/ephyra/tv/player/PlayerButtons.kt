package ephyra.tv.player

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.rememberTrackFormatter
import ephyra.shared.ui.theme.Colors
import ephyra.tv.R
import ephyra.tv.components.AudioMenu
import ephyra.tv.components.SubtitlesMenu
import ephyra.tv.components.glass
import ephyra.tv.components.pill
import ephyra.tv.ui.TextStyles

@Composable
fun PlayButton(plays: Boolean, press: () -> Unit, modifier: Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val name = stringResource(if (plays) Shared.string.player_pause else Shared.string.play)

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
        Icon(if (plays) Shared.drawable.ic_player_pause else Shared.drawable.ic_player_play, Colors.OnPrimary)
    }
}

@Composable
fun TrackButtons(version: MediaVersion, tracks: PlaybackTracks, select: (PlaybackSelection) -> Unit, inMenu: (Boolean) -> Unit) {
    val texts = rememberTrackFormatter()
    val audio = version.audio.find { it.index == tracks.audio }
    val subtitles = version.subtitles.find { it.index == tracks.subtitles }
    val off = stringResource(Shared.string.track_off)

    if (version.audio.isNotEmpty()) {
        TrackButton(Shared.drawable.ic_audio, stringResource(Shared.string.track_audio), texts.language(audio?.language), inMenu) { open, close ->
            AudioMenu(open, version, tracks, select, close, short = true)
        }
    }
    if (version.subtitles.isNotEmpty()) {
        val value = subtitles?.let { texts.language(it.language) } ?: off
        TrackButton(Shared.drawable.ic_subtitles, stringResource(Shared.string.track_subtitles), value, inMenu) { open, close ->
            SubtitlesMenu(open, version, tracks, select, close, short = true)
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
    menu: @Composable (open: Boolean, close: () -> Unit) -> Unit,
) {
    var opened by remember { mutableStateOf(false) }

    fun open(now: Boolean) {
        opened = now
        inMenu(now)
    }

    Box {
        PlayerButton(icon, value, { open(true) }, Modifier.semantics { contentDescription = name }, on = opened, opens = R.drawable.ic_open)
        menu(opened) { open(false) }
    }
}

/** An icon and a word. Purple when what it opened is there. [opens] is the arrow of one with a menu */
@Composable
fun PlayerButton(
    @DrawableRes icon: Int,
    text: String,
    press: () -> Unit,
    modifier: Modifier = Modifier,
    on: Boolean = false,
    @DrawableRes opens: Int? = null,
) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val white = focused && !on
    val color = if (white) Colors.OnPrimary else Colors.OnGlass

    Row(
        modifier
            .height(40.dp)
            .drawBehind { if (white) pill(Colors.Primary) else glass(on) }
            .clickable(remote, indication = null, role = Role.Button, onClick = press)
            .padding(horizontal = 18.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Icon(icon, color)
        Label(text, TextStyles.PlayerButton, color, maxLines = 1)
        if (opens != null) Icon(opens, color)
    }
}
