package ephyra.mobile.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.core.MediaVersion
import ephyra.core.PlaybackSelection
import ephyra.core.PlaybackTracks
import ephyra.mobile.R
import ephyra.mobile.components.Option
import ephyra.mobile.components.OptionLines
import ephyra.mobile.components.OptionList
import ephyra.mobile.components.PopoverCard
import ephyra.mobile.components.Sheet
import ephyra.mobile.components.SheetFrame
import ephyra.mobile.components.audioOptions
import ephyra.mobile.components.subtitlesOptions
import ephyra.shared.look.Colors
import ephyra.shared.look.fade
import java.text.NumberFormat

private val Speeds = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/**
 * What the buttons under the bar open. They are a part of the page, and not windows of their own as on other pages, since Android's
 * bars would come back with such a window. [list] has the episodes or the chapters
 */
@Composable
fun PlayerPanels(
    controls: ControlsState,
    version: MediaVersion,
    tracks: PlaybackTracks,
    select: (PlaybackSelection) -> Unit,
    list: @Composable () -> Unit,
) {
    AnimatedVisibility(controls.panel != null, enter = fadeIn(fade()), exit = fadeOut(fade())) {
        Spacer(Modifier.fillMaxSize().background(Colors.Film.copy(alpha = .6f)))
    }
    Opening(controls.panel == PlayerPanel.List) { shown ->
        SheetFrame(shown, controls::closePanel, header = {}) { list() }
    }
    Options(controls, PlayerPanel.Speed, speedOptions(controls))
    Options(controls, PlayerPanel.Audio, audioOptions(version, tracks, select))
    Options(controls, PlayerPanel.Subtitles, subtitlesOptions(version, tracks, select))
}

@Composable
private fun speedOptions(controls: ControlsState) = OptionList(
    stringResource(R.string.player_speed),
    Speeds.map { Option(speedText(it)) },
    selected = Speeds.indexOf(controls.speed),
    choose = { controls.playAt(Speeds[it]) },
)

@Composable
fun speedText(speed: Float) = stringResource(R.string.player_times, NumberFormat.getInstance().format(speed))

/** From the bottom of a phone, and over the buttons of a tablet */
@Composable
private fun Options(controls: ControlsState, panel: PlayerPanel, options: OptionList) = Opening(controls.panel == panel) { shown ->
    val close = controls::closePanel

    if (isBig()) {
        Corner(shown, close) { PopoverCard(options.title, options.detail) { OptionLines(options, close) } }
    } else {
        Sheet(shown, close, options.title, options.detail) { OptionLines(options, close) }
    }
}

/** Keeps the [panel] until it is out of sight */
@Composable
private fun Opening(open: Boolean, panel: @Composable (MutableTransitionState<Boolean>) -> Unit) {
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (shown.currentState || open) panel(shown)
}

@Composable
private fun Corner(shown: MutableTransitionState<Boolean>, close: () -> Unit, card: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = close), Alignment.BottomEnd) {
        AnimatedVisibility(shown, Modifier.padding(playerEdges()).padding(bottom = 88.dp), fadeIn(fade()), fadeOut(fade())) { card() }
    }
}
