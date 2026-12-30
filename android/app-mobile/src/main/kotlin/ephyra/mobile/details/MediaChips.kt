package ephyra.mobile.details

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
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
import ephyra.mobile.components.Option
import ephyra.mobile.components.OptionList
import ephyra.mobile.components.OptionsPanel
import ephyra.mobile.components.Panel
import ephyra.mobile.components.ValueChip
import ephyra.mobile.components.audioOptions
import ephyra.mobile.components.subtitlesOptions
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.beyondEdges
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sideEdges
import ephyra.mobile.ui.windowSize
import ephyra.shared.R as Shared
import ephyra.shared.features.details.AboutFormatter
import ephyra.shared.features.details.SelectedMedia
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.joinParts
import ephyra.shared.ui.format.rememberTrackFormatter
import ephyra.shared.ui.theme.Colors

/**
 * What will play. Audio and Subtitles are chosen here, and so is Video when there is more than one version. The chips are in one row,
 * which scrolls from one side of the screen to the other when they do not fit.
 */
@Composable
fun MediaChips(versions: List<MediaVersion>, file: SelectedMedia, actions: DetailsActions, modifier: Modifier = Modifier) {
    val texts = rememberTrackFormatter()
    val (version, tracks) = file
    val video = version.video
    val edges = sideEdges()
    // One for each layout. The chips can all fit on a phone on its side, which would send the row of the upright phone back to its start
    val narrowScroll = rememberScrollState()
    val wideScroll = rememberScrollState()

    Row(
        modifier
            .beyondEdges(edges)
            .wrapContentWidth(Alignment.Start, unbounded = true) // As wide as the screen, also where the column of the texts is narrower
            .width(windowSize().width)
            .horizontalScroll(if (isWide()) wideScroll else narrowScroll)
            .padding(edges),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Icon(Shared.drawable.ic_info, Colors.Secondary, Modifier.size(18.dp))
        if (video != null || versions.size > 1) {
            Opens(stringResource(Shared.string.track_video), video?.let(texts::quality) ?: version.name) { open, close ->
                when {
                    versions.size > 1 -> OptionsPanel(open, versionOptions(versions, version, actions.version), close)
                    video != null -> VideoPanel(open, video, close)
                }
            }
        }
        if (version.audio.isNotEmpty()) {
            val audio = version.audio.find { it.index == tracks.audio }
            Opens(stringResource(Shared.string.track_audio), audio?.let(texts::summary) ?: stringResource(Shared.string.track_unknown)) { open, close ->
                OptionsPanel(open, audioOptions(version, tracks, actions.select), close)
            }
        }
        if (version.subtitles.isNotEmpty()) {
            val subtitles = version.subtitles.find { it.index == tracks.subtitles }
            val value = subtitles?.let { texts.language(it.language) } ?: stringResource(Shared.string.track_off)
            Opens(stringResource(Shared.string.track_subtitles), value) { open, close ->
                OptionsPanel(open, subtitlesOptions(version, tracks, actions.select), close)
            }
        }
    }
}

/** A chip with what opens for it */
@Composable
private fun Opens(name: String, value: String, panel: @Composable (open: Boolean, close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }

    Box {
        ValueChip(name, value, open, { open = true })
        panel(open) { open = false }
    }
}

@Composable
private fun versionOptions(versions: List<MediaVersion>, current: MediaVersion, choose: (String) -> Unit): OptionList {
    val resources = LocalResources.current
    val texts = rememberTrackFormatter()
    val about = remember(resources) { AboutFormatter(resources) }

    return OptionList(
        stringResource(Shared.string.track_video),
        versions.map { Option(it.name, joinParts(it.video?.let(texts::format), about.fileInfo(it))) },
        selected = versions.indexOf(current),
        choose = { choose(versions[it].id) },
        pluralStringResource(Shared.plurals.track_versions, versions.size, versions.size),
    )
}

/** Only tells */
@Composable
private fun VideoPanel(open: Boolean, video: VideoTrack, close: () -> Unit) {
    val resources = LocalResources.current
    val texts = rememberTrackFormatter()
    val facts = remember(video, resources) { AboutFormatter(resources).videoFacts(video, texts) }

    Panel(open, stringResource(Shared.string.track_video), texts.format(video), close) {
        Column(Modifier.padding(top = 4.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
            for ((name, value) in facts) Row {
                Label(name, TextStyles.Fact, Colors.Detail, maxLines = 1, Modifier.width(128.dp))
                Label(value, TextStyles.Fact, Colors.Text)
            }
        }
    }
}
