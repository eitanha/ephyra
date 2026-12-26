package ephyra.mobile.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.features.player.RemainingTime
import ephyra.shared.features.player.SeekPreview
import ephyra.shared.features.player.SeekPreviewImage
import ephyra.shared.features.player.centeredAbove
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.format.formatTimestamp
import ephyra.shared.ui.theme.Colors
import kotlin.time.Duration.Companion.milliseconds

/** Where the film is, and the time that is left. A finger on it moves its mark, and lifting it goes on from there. [preview] shows what is at the mark */
@Composable
fun SeekBar(controls: ControlsState, preview: SeekPreview?, modifier: Modifier = Modifier) {
    val name = stringResource(Shared.string.player_position)
    val whole = controls.length.coerceAtLeast(1.milliseconds)
    val mark = (controls.markPosition / whole).toFloat().coerceIn(0f, 1f)
    val time = formatTimestamp(controls.markPosition)

    Row(modifier, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
                .seeks(controls)
                .drawBehind { bar(mark, old = (controls.position / whole).toFloat().takeIf { controls.seeking }) }
                .semantics {
                    contentDescription = name
                    stateDescription = time
                    progressBarRangeInfo = ProgressBarRangeInfo(mark, 0f..1f)
                    setProgress { part ->
                        controls.seek(part)
                        controls.endSeeking()
                        true
                    }
                },
        ) {
            if (controls.seeking) Time(time, mark)
            if (controls.seeking && preview != null) SeekPreviewImage(preview, playerSizes().preview, Modifier.centeredAbove(mark, gap = 34.dp))
        }
        RemainingTime(controls.length, controls.markPosition, TextStyles.PlayerTime)
    }
}

/** The mark follows the finger, from where it comes down. When something else takes the finger away, the film stays where it is */
private fun Modifier.seeks(controls: ControlsState) = pointerInput(controls) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        controls.seek(down.position.x / size.width)
        val lifted = horizontalDrag(down.id) {
            it.consume()
            controls.seek(it.position.x / size.width)
        }
        if (lifted) controls.endSeeking() else controls.stopSeeking()
    }
}

/** The time at the mark, over it */
@Composable
private fun Time(time: String, mark: Float) = Label(
    time,
    TextStyles.SeekTime,
    Colors.Text,
    maxLines = 1,
    Modifier
        .centeredAbove(mark, gap = 2.dp)
        .background(Colors.Panel, CircleShape)
        .border(1.dp, Colors.PanelLine, CircleShape)
        .padding(horizontal = 10.dp, vertical = 4.dp),
)

/** Thicker and with a knob while the user seeks. [old] is where the film still is then */
private fun DrawScope.bar(mark: Float, old: Float?) {
    val height = if (old != null) 6.dp.toPx() else 4.dp.toPx()
    val top = center.y - height / 2
    val corner = CornerRadius(height / 2)
    val at = size.width * mark

    drawRoundRect(Colors.ProgressTrack, Offset(0f, top), Size(size.width, height), corner)
    drawRoundRect(Colors.Progress, Offset(0f, top), Size(at, height), corner)
    if (old == null) return

    val tick = Size(2.dp.toPx(), 12.dp.toPx())
    drawRoundRect(Colors.OldPosition, Offset(size.width * old - tick.width / 2, center.y - tick.height / 2), tick, CornerRadius(1.dp.toPx()))
    drawCircle(Colors.On, 17.dp.toPx(), Offset(at, center.y))
    drawCircle(Colors.Progress, 11.dp.toPx(), Offset(at, center.y))
}
