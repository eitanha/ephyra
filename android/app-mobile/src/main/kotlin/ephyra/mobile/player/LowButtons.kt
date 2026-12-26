package ephyra.mobile.player

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.PlaybackTracks
import ephyra.mobile.R
import ephyra.mobile.components.glass
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.press
import ephyra.shared.R as Shared
import ephyra.shared.features.player.NowPlaying
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.rememberTrackFormatter
import ephyra.shared.ui.theme.Colors

/** Under the bar: the episodes or the chapters, and what the film plays with. Each opens its panel */
@Composable
fun LowButtons(controls: ControlsState, now: NowPlaying, tracks: PlaybackTracks) {
    val version = now.version

    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        ListButton(now) { controls.open(PlayerPanel.List) }
        Spacer(Modifier.weight(1f))
        ValueButton(R.drawable.ic_speed, stringResource(R.string.player_speed), speedText(controls.speed)) { controls.open(PlayerPanel.Speed) }
        if (version.audio.isNotEmpty()) {
            val language = version.audio.find { it.index == tracks.audio }?.language
            ValueButton(Shared.drawable.ic_audio, stringResource(Shared.string.track_audio), rememberTrackFormatter().language(language)) {
                controls.open(PlayerPanel.Audio)
            }
        }
        if (version.subtitles.isNotEmpty()) {
            val chosen = version.subtitles.find { it.index == tracks.subtitles }
            val value = if (chosen == null) stringResource(Shared.string.track_off) else rememberTrackFormatter().language(chosen.language)
            ValueButton(Shared.drawable.ic_subtitles, stringResource(Shared.string.track_subtitles), value) {
                controls.open(PlayerPanel.Subtitles)
            }
        }
    }
}

/** A movie without chapters has none */
@Composable
private fun ListButton(now: NowPlaying, open: () -> Unit) = when {
    now.item.seriesId != null -> PlayerPill(Shared.drawable.ic_episodes, stringResource(Shared.string.details_episodes), open)
    now.chapters.isNotEmpty() -> PlayerPill(Shared.drawable.ic_chapters, stringResource(Shared.string.details_chapters), open)
    else -> Unit
}

/** Shows what is chosen of [name], and opens the panel to change it */
@Composable
private fun ValueButton(@DrawableRes icon: Int, name: String, value: String, open: () -> Unit) =
    PlayerPill(icon, value, open, says = "$name: $value", opens = true)

/** An icon and a word. A small window has no room for the word. One that [opens] a panel to choose in has an arrow */
@Composable
private fun PlayerPill(@DrawableRes icon: Int, text: String, press: () -> Unit, says: String = text, opens: Boolean = false) {
    Row(
        Modifier
            .press(press)
            .semantics { contentDescription = says }
            .glass()
            .height(playerSizes().pill)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Icon(icon, Colors.OnGlass, Modifier.size(18.dp))
        if (!isWide()) return@Row
        Label(text, TextStyles.MediumButton, Colors.OnGlass, maxLines = 1, Modifier.clearAndSetSemantics {})
        if (opens) Icon(Shared.drawable.ic_down, Colors.OnGlass, Modifier.size(18.dp))
    }
}
