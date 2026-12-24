package ephyra.tv.components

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
import kotlinx.coroutines.flow.map

/** Chooses the audio at a button. [short] leaves out what only matters before the film. It is for the player, where the button is at the right */
@Composable
fun AudioMenu(open: Boolean, version: MediaVersion, tracks: PlaybackTracks, select: (PlaybackSelection) -> Unit, close: () -> Unit, short: Boolean = false) {
    val texts = trackTexts()
    val audio = version.audio

    Menu(
        open,
        stringResource(Shared.string.track_audio),
        pluralStringResource(Shared.plurals.track_count, audio.size, audio.size),
        audio.map { if (short) MenuLine(texts.line(it)) else MenuLine(texts.language(it.language), texts.detail(it)) },
        selected = audio.indexOfFirst { it.index == tracks.audio },
        choose = { select(PlaybackSelection.Audio(audio[it].index)) },
        close,
        atRight = short,
    )
}

/** The same for subtitles, which can also be off */
@Composable
fun SubtitlesMenu(open: Boolean, version: MediaVersion, tracks: PlaybackTracks, select: (PlaybackSelection) -> Unit, close: () -> Unit, short: Boolean = false) {
    val texts = trackTexts()
    val subtitles = version.subtitles
    val off = MenuLine(stringResource(Shared.string.track_off))

    Menu(
        open,
        stringResource(Shared.string.track_subtitles),
        pluralStringResource(Shared.plurals.track_count, subtitles.size, subtitles.size),
        listOf(off) + subtitles.map { if (short) MenuLine(texts.line(it)) else MenuLine(texts.language(it.language), texts.detail(it)) },
        selected = 1 + subtitles.indexOfFirst { it.index == tracks.subtitles },
        choose = { select(PlaybackSelection.Subtitles(subtitles.getOrNull(it - 1)?.index)) },
        close,
        atRight = short,
    )
}

@Composable
fun trackTexts(): TrackTexts {
    val resources = LocalResources.current
    return remember(resources) { TrackTexts(resources) }
}
