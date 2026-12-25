package ephyra.mobile.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ephyra.mobile.R
import ephyra.mobile.components.glass
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.look.fade
import java.text.NumberFormat
import kotlin.math.absoluteValue

/** What the fingers on the film do right now */
@Composable
fun GestureSigns(gestures: Gestures, skipSeconds: Int) {
    WhileThere(gestures.level) { LevelSign(it) }
    WhileThere(gestures.skipped) { Skipped(it, skipSeconds) }
    WhileThere(gestures.fastSpeed) { FastSign(it) }
}

/** Fades in with the first value and out with the last one */
@Composable
private fun <T : Any> WhileThere(value: T?, content: @Composable BoxScope.(T) -> Unit) = AnimatedContent(
    value,
    Modifier.fillMaxSize(),
    transitionSpec = { fadeIn(fade()) togetherWith fadeOut(fade()) },
    contentKey = { it != null },
    label = "gesture",
) { shown -> Box(Modifier.fillMaxSize()) { if (shown != null) content(shown) } }

@Composable
private fun BoxScope.LevelSign(level: MovedLevel) {
    val left = level.side == Side.Left
    val dark = listOf(Colors.Film.copy(alpha = .45f), Color.Transparent)

    Spacer(
        Modifier
            .align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
            .fillMaxHeight()
            .fillMaxWidth(.34f)
            .background(Brush.horizontalGradient(if (left) dark else dark.reversed())),
    )
    Column(
        Modifier
            .align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
            .padding(playerEdges())
            .padding(horizontal = 16.dp)
            .width(56.dp)
            .glass()
            .padding(top = 16.dp, bottom = 14.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterHorizontally,
    ) {
        Icon(if (left) R.drawable.ic_brightness else Shared.drawable.ic_audio, Colors.Text, Modifier.size(22.dp))
        Box(Modifier.size(6.dp, 140.dp).clip(CircleShape).background(Colors.ProgressLine), Alignment.BottomCenter) {
            Spacer(Modifier.fillMaxWidth().fillMaxHeight(level.part).background(Colors.Progress, CircleShape))
        }
        Label(NumberFormat.getPercentInstance().format(level.part), TextStyles.PlayerDetail, Colors.Text, lines = 1)
    }
}

/** Over a part of a big circle, whose middle is beyond the edge */
@Composable
private fun BoxScope.Skipped(seconds: Int, skipSeconds: Int) {
    val back = seconds < 0

    Column(
        Modifier
            .align(if (back) Alignment.CenterStart else Alignment.CenterEnd)
            .fillMaxHeight()
            .fillMaxWidth(.38f)
            .drawBehind {
                val circle = Size(size.width * 1.375f, size.height * 1.2f)
                val beside = if (back) size.width - circle.width else 0f
                drawOval(Colors.Skipped, Offset(beside, -size.height * .1f), circle)
            },
        Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        SkipSign(if (back) -skipSeconds else skipSeconds, 44.dp)
        Label(
            stringResource(if (back) R.string.player_skipped_back else R.string.player_skipped, seconds.absoluteValue),
            TextStyles.PlayerSign,
            Colors.Text,
            lines = 1,
        )
    }
}

@Composable
private fun BoxScope.FastSign(speed: Float) = Row(
    Modifier
        .align(Alignment.TopCenter)
        .padding(top = 24.dp)
        .background(Colors.OverFilm, CircleShape)
        .border(1.dp, Colors.GlassLine, CircleShape)
        .padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
) {
    Icon(R.drawable.ic_fast, Colors.Text, Modifier.size(16.dp))
    Label(speedText(speed), TextStyles.PlayerDetail, Colors.Text, lines = 1)
}
