package ephyra.mobile.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.mobile.R
import ephyra.mobile.components.ButtonSize
import ephyra.mobile.components.GlassButton
import ephyra.mobile.components.PrimaryButton
import ephyra.mobile.ui.TextStyles
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Label
import ephyra.shared.look.MOVE
import ephyra.shared.look.Move
import ephyra.shared.look.fade
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.format.joinParts
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** How long before the end the next episode is announced */
private val ANNOUNCE = 15.seconds

/** In how many seconds the next one starts, or null while that is not soon. A faster film is there earlier */
fun nextIn(position: Duration, length: Duration, speed: Float): Int? {
    if (!length.isPositive()) return null
    val seconds = ceil((length - position) / 1.seconds / speed).toInt()
    return seconds.coerceAtLeast(0).takeIf { it.seconds <= ANNOUNCE }
}

/**
 * What the film offers by itself, also without the controls: to skip the intro, and the [next] episode, which is null when none will
 * start. It makes room for the controls, so it is never over the bar
 */
@Composable
fun OverTheEnd(controls: ControlsState, next: Item?, actions: PlayerActions, modifier: Modifier = Modifier) {
    val bottom by animateDpAsState(if (controls.shown) playerSizes().over else playerSizes().edge, tween(MOVE, easing = Move), label = "over the end")
    val seconds by remember(controls) { derivedStateOf { nextIn(controls.position, controls.length, controls.speed) } }
    val hasRoom = isBig() || !controls.shown // On a phone the card would cover the buttons in the middle

    Box(modifier.offset { IntOffset(0, -bottom.roundToPx()) }.padding(playerEdges())) {
        AnimatedVisibility(controls.offersSkip, enter = fadeIn(fade()), exit = fadeOut(fade())) {
            PrimaryButton(stringResource(Shared.string.player_skip_intro), controls::skipIntro, Shared.drawable.ic_skip, ButtonSize.Medium)
        }
        if (next != null && hasRoom && !controls.seeking && !controls.locked) seconds?.let { UpNext(next, it, { actions.play(next.id) }, actions.declineNext) }
    }
}

private val CardShape = RoundedCornerShape(10.dp)

@Composable
private fun UpNext(next: Item, seconds: Int, play: () -> Unit, decline: () -> Unit) {
    val resources = LocalResources.current
    val title = remember(next, resources) { joinParts(ItemFormatter(resources).episodeNumber(next), next.name) }

    Column(
        Modifier
            .width(320.dp)
            .background(Colors.OverFilm, CardShape)
            .border(1.dp, Colors.GlassLine, CardShape)
            .pointerInput(Unit) {} // A tap on it is not one on the film
            .padding(16.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Label(stringResource(R.string.player_next_in, seconds), TextStyles.PlayerDetail, Colors.Secondary, lines = 1)
        Label(title, TextStyles.MediumButton, Colors.Text, lines = 1)
        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp)) {
            PrimaryButton(stringResource(R.string.player_play_now), play, size = ButtonSize.Medium, modifier = Modifier.weight(1f))
            GlassButton(stringResource(Shared.string.cancel), decline, size = ButtonSize.Medium, modifier = Modifier.weight(1f))
        }
    }
}
