package ephyra.mobile.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.shared.R as Shared
import ephyra.shared.texts.TrackTexts

/** The audio of a file, for Details and for the player */
@Composable
fun audioOptions(version: MediaVersion, tracks: PlaybackTracks, select: (PlaybackSelection) -> Unit): OptionList {
    val texts = trackTexts()
    val audio = version.audio

    return OptionList(
        stringResource(Shared.string.track_audio),
        audio.map { Option(texts.language(it.language), texts.detail(it)) },
        selected = audio.indexOfFirst { it.index == tracks.audio },
        choose = { select(PlaybackSelection.Audio(audio[it].index)) },
        pluralStringResource(Shared.plurals.track_count, audio.size, audio.size),
    )
}

/** The same for subtitles, which can also be off */
@Composable
fun subtitlesOptions(version: MediaVersion, tracks: PlaybackTracks, select: (PlaybackSelection) -> Unit): OptionList {
    val texts = trackTexts()
    val subtitles = version.subtitles

    return OptionList(
        stringResource(Shared.string.track_subtitles),
        listOf(Option(stringResource(Shared.string.track_off))) + subtitles.map { Option(texts.language(it.language), texts.detail(it)) },
        selected = 1 + subtitles.indexOfFirst { it.index == tracks.subtitles },
        choose = { select(PlaybackSelection.Subtitles(subtitles.getOrNull(it - 1)?.index)) },
        pluralStringResource(Shared.plurals.track_count, subtitles.size, subtitles.size),
    )
}

@Composable
fun trackTexts(): TrackTexts {
    val resources = LocalResources.current
    return remember(resources) { TrackTexts(resources) }
}
