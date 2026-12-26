package ephyra.mobile.player

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ephyra.mobile.R
import ephyra.mobile.components.glass
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.shared.ui.theme.fadeSpec
import java.text.NumberFormat
import kotlin.time.Duration

/** What the fingers on the film do right now */
@Composable
fun GestureSigns(gestures: Gestures, skipInterval: Duration) {
    WhileThere(gestures.level) { LevelSign(it) }
    Ripples(gestures.ripple)
    WhileThere(gestures.skipped) { Skipped(it, skipInterval) }
    WhileThere(gestures.fastSpeed) { FastSign(it) }
}

/** Fades in with the first value and out with the last one */
@Composable
private fun <T : Any> WhileThere(value: T?, content: @Composable BoxScope.(T) -> Unit) = AnimatedContent(
    value,
    Modifier.fillMaxSize(),
    transitionSpec = { fadeIn(fadeSpec()) togetherWith fadeOut(fadeSpec()) },
    contentKey = { it != null },
    label = "gesture",
) { shown -> Box(Modifier.fillMaxSize()) { if (shown != null) content(shown) } }

/** At the side without the finger, which would cover it */
@Composable
private fun BoxScope.LevelSign(level: MovedLevel) {
    val left = level.side == Side.Right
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
        Icon(level.side.icon(), Colors.Text, Modifier.size(22.dp))
        Box(Modifier.size(6.dp, 140.dp).clip(CircleShape).background(Colors.ProgressTrack), Alignment.BottomCenter) {
            Spacer(Modifier.fillMaxWidth().fillMaxHeight(level.part).background(Colors.Progress, CircleShape))
        }
        Label(NumberFormat.getPercentInstance().format(level.part), TextStyles.PlayerDetail, Colors.Text, maxLines = 1)
    }
}

@DrawableRes
private fun Side.icon() = when (this) {
    Side.Left -> R.drawable.ic_brightness
    Side.Right -> Shared.drawable.ic_audio
}

/** How much of the film's width shows a skip */
private const val SKIP_PART = .38f

/** The part of the film that shows a skip at this [side]: of a big circle, whose middle is beyond the edge */
private data class SkipPart(private val side: Side) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val part = size.width * SKIP_PART
        val circle = Size(part * 1.375f, size.height * 1.2f)
        val start = if (side == Side.Left) part - circle.width else size.width - part

        return Outline.Generic(Path().apply { addOval(Rect(Offset(start, -size.height * .1f), circle)) })
    }
}

/** The next tap has a ripple of its own, which spreads while the one before fades */
@Composable
private fun Ripples(last: SkipRipple?) = AnimatedContent(
    last,
    Modifier.fillMaxSize(),
    transitionSpec = { EnterTransition.None togetherWith fadeOut(fadeSpec()) },
    label = "ripple",
) { ripple -> Box(Modifier.fillMaxSize()) { if (ripple != null) Ripple(ripple) } }

/** How long a ripple spreads, in ms. Android's own is so quick on a part this big that nobody sees it spread */
private const val SPREAD = 450

@Composable
private fun Ripple(ripple: SkipRipple) {
    val spread = remember { Animatable(0f) }

    LaunchedEffect(Unit) { spread.animateTo(1f, tween(SPREAD, easing = LinearOutSlowInEasing)) }
    Spacer(
        Modifier.fillMaxSize().clip(SkipPart(ripple.side)).drawBehind {
            val whole = Offset(size.width / 2, size.height).getDistance() // From any place of a half to its farthest corner
            drawCircle(Colors.SkipRipple, whole * spread.value, ripple.at)
        },
    )
}

@Composable
private fun BoxScope.Skipped(skipped: Duration, skipInterval: Duration) {
    val back = skipped.isNegative()

    Spacer(Modifier.fillMaxSize().background(Colors.Skipped, SkipPart(if (back) Side.Left else Side.Right)))
    Column(
        Modifier.align(if (back) Alignment.CenterStart else Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(SKIP_PART),
        Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        SkipSign(if (back) -skipInterval else skipInterval, 44.dp)
        Label(
            stringResource(if (back) R.string.player_skipped_back else R.string.player_skipped, skipped.absoluteValue.inWholeSeconds),
            TextStyles.PlayerSign,
            Colors.Text,
            maxLines = 1,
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
    Label(speedText(speed), TextStyles.PlayerDetail, Colors.Text, maxLines = 1)
}
