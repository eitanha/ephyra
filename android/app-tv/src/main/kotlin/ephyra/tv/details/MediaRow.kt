package ephyra.tv.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.core.MediaVersion
import ephyra.core.VideoTrack
import ephyra.shared.R as Shared
import ephyra.shared.features.details.AboutFormatter
import ephyra.shared.features.details.SelectedMedia
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.format.rememberTrackFormatter
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.AudioMenu
import ephyra.tv.components.Chip
import ephyra.tv.components.Menu
import ephyra.tv.components.MenuLine
import ephyra.tv.components.Panel
import ephyra.tv.components.SubtitlesMenu
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.rememberParts
import ephyra.tv.ui.startFocus
import kotlinx.coroutines.flow.map

/** What will play. Audio and Subtitles are menus, and so is Video when there is more than one version */
@Composable
fun MediaRow(versions: List<MediaVersion>, file: SelectedMedia, choose: DetailsChoices, modifier: Modifier = Modifier) {
    val texts = rememberTrackFormatter()
    val (version, tracks) = file
    val video = version.video
    val audio = version.audio.find { it.index == tracks.audio }
    val subtitles = version.subtitles.find { it.index == tracks.subtitles }
    val parts = rememberParts()

    with(parts) {
        Row(modifier.parts(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Icon(Shared.drawable.ic_info, Colors.Secondary)
            if (video != null || versions.size > 1) {
                Opens(stringResource(Shared.string.track_video), video?.let(texts::quality) ?: version.name, Modifier.part(0)) { open, close ->
                    when {
                        versions.size > 1 -> VersionMenu(open, versions, version, choose.version, close)
                        video != null -> VideoPanel(open, video, close)
                    }
                }
            }
            if (version.audio.isNotEmpty()) {
                val value = audio?.let(texts::summary) ?: stringResource(Shared.string.track_unknown)
                Opens(stringResource(Shared.string.track_audio), value, Modifier.part(1)) { open, close ->
                    AudioMenu(open, version, tracks, choose.select, close)
                }
            }
            if (version.subtitles.isNotEmpty()) {
                val value = subtitles?.let { texts.language(it.language) } ?: stringResource(Shared.string.track_off)
                Opens(stringResource(Shared.string.track_subtitles), value, Modifier.part(2)) { open, close ->
                    SubtitlesMenu(open, version, tracks, choose.select, close)
                }
            }
        }
    }
}

/** A chip with something that opens under it. Closing that brings the remote back to the chip by itself */
@Composable
private fun Opens(text: String, value: String, modifier: Modifier, panel: @Composable (open: Boolean, close: () -> Unit) -> Unit) {
    var opened by remember { mutableStateOf(false) }

    Box(modifier) {
        Chip(text, { opened = true }, on = opened, height = 28.dp, value = value)
        panel(opened) { opened = false }
    }
}

@Composable
private fun VersionMenu(open: Boolean, versions: List<MediaVersion>, current: MediaVersion, choose: (String) -> Unit, close: () -> Unit) {
    val resources = LocalResources.current
    val texts = rememberTrackFormatter()
    val about = remember(resources) { AboutFormatter(resources) }

    Menu(
        open,
        stringResource(Shared.string.track_video),
        pluralStringResource(Shared.plurals.track_versions, versions.size, versions.size),
        versions.map { MenuLine(it.name, joinParts(it.video?.let(texts::format), about.fileInfo(it))) },
        selected = versions.indexOf(current),
        choose = { choose(versions[it].id) },
        close,
    )
}

/** Only tells, so OK closes it like Back */
@Composable
private fun VideoPanel(open: Boolean, video: VideoTrack, close: () -> Unit) {
    val resources = LocalResources.current
    val texts = rememberTrackFormatter()
    val facts = remember(video, resources) { AboutFormatter(resources).videoFacts(video, texts) }

    Panel(open, stringResource(Shared.string.track_video), texts.format(video), close) {
        Column(
            Modifier.startFocus().clickable(null, indication = null, onClick = close).padding(10.dp, 4.dp, 10.dp, 6.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            for ((name, value) in facts) Row {
                Label(name, TextStyles.MenuDetail, Colors.Detail, maxLines = 1, modifier = Modifier.width(100.dp))
                Label(value, TextStyles.MenuDetail, Colors.Text, maxLines = 1)
            }
        }
    }
}
