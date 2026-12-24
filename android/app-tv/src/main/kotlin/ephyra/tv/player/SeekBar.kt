package ephyra.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import ephyra.shared.player.Preview
import ephyra.tv.R
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.clock

/** Where the film is, and the time that is left. Left and Right move its mark, and OK goes on from there. [preview] shows what is at the mark */
@Composable
fun SeekBar(controls: ControlsState, lengthMs: Long, preview: Preview?, modifier: Modifier = Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val name = stringResource(R.string.player_position)
    val whole = lengthMs.coerceAtLeast(1).toFloat()
    val mark = controls.markMs / whole
    val time = clock(controls.markMs)

    Row(modifier, Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .height(24.dp)
                .focusRequester(controls.bar)
                .focusProperties { // The bar is so wide that the nearest buttons are not the expected ones
                    up = if (controls.offersSkip) controls.skipButton else controls.exitButton
                    down = controls.playButton
                }
                .seeks(controls)
                .drawBehind { bar(mark, old = (controls.positionMs / whole).takeIf { controls.seeking }, focused) }
                .clickable(remote, indication = null, onClick = controls::playOrPause)
                .semantics {
                    contentDescription = name
                    stateDescription = time
                },
        ) {
            if (controls.seeking) Time(time, mark)
            if (controls.seeking && preview != null) SeekPicture(preview, Modifier.over(mark, gap = 40.dp))
        }
        Label(clock((lengthMs - controls.markMs).coerceAtLeast(0)), TextStyles.PlayerTime, Colors.Text, lines = 1)
    }
}

/** Left and Right seek. From another place than the bar, the first press also takes the remote there */
fun Modifier.seeks(controls: ControlsState) = onKeyEvent { seek(it, controls) }

private fun seek(event: KeyEvent, controls: ControlsState): Boolean {
    val by = when (event.key) {
        Key.DirectionLeft -> -1
        Key.DirectionRight -> 1
        else -> return false
    }
    if (event.type == KeyEventType.KeyDown) controls.seek(by, event.nativeKeyEvent.repeatCount)
    return true
}

/** The time at the mark, over it */
@Composable
private fun Time(time: String, mark: Float) = Label(
    time,
    TextStyles.SeekTime,
    Colors.Text,
    lines = 1,
    modifier = Modifier
        .over(mark, gap = 6.dp)
        .background(Colors.Panel, CircleShape)
        .border(1.dp, Colors.PanelLine, CircleShape)
        .padding(horizontal = 10.dp, vertical = 4.dp),
)

/** Thicker and with a knob while it has the focus. [old] is where the film still is */
private fun DrawScope.bar(mark: Float, old: Float?, focused: Boolean) {
    val height = if (focused) 5.dp.toPx() else 3.dp.toPx()
    val top = center.y - height / 2
    val corner = CornerRadius(height / 2)
    val at = size.width * mark.coerceIn(0f, 1f)

    drawRoundRect(Colors.ProgressLine, Offset(0f, top), Size(size.width, height), corner)
    drawRoundRect(Colors.Progress, Offset(0f, top), Size(at, height), corner)
    if (old != null) {
        val tick = Size(2.dp.toPx(), 11.dp.toPx())
        drawRoundRect(Colors.Text.copy(alpha = .7f), Offset(size.width * old - tick.width / 2, center.y - tick.height / 2), tick, CornerRadius(1.dp.toPx()))
    }
    if (!focused) return

    drawCircle(Colors.On, 15.dp.toPx(), Offset(at, center.y))
    drawCircle(Colors.Progress, 9.dp.toPx(), Offset(at, center.y))
}
