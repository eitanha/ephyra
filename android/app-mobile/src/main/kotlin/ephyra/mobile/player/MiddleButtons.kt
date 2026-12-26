package ephyra.mobile.player

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import ephyra.core.ItemId
import ephyra.mobile.R
import ephyra.mobile.components.IconButton
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.shared.R as Shared
import ephyra.shared.features.player.NowPlaying
import ephyra.shared.playback.PlayerStatus
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import kotlin.time.Duration

/** Plays and pauses, skips, and goes to the other episodes, which a movie does not have. In split screen they are closer together */
@Composable
fun MiddleButtons(
    controls: ControlsState,
    now: NowPlaying,
    status: PlayerStatus,
    skipInterval: Duration,
    play: (ItemId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val size = playerSizes().episode
    val isEpisode = now.item.seriesId != null
    val before = { if (!controls.startAgain()) now.previous?.let { play(it.id) } }

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (isEpisode) {
            PlayerIcon(R.drawable.ic_previous, stringResource(R.string.player_previous), size) { before() }
            Gap()
        }
        SkipButton(-skipInterval, R.plurals.player_back) { controls.skip(-skipInterval) }
        Gap()
        PlayOrPause(status, controls::playOrPause)
        Gap()
        SkipButton(skipInterval, R.plurals.player_forward) { controls.skip(skipInterval) }
        if (isEpisode) {
            Gap()
            NextButton(now, play)
        }
    }
}

/** Takes what the buttons leave free, and no more than its size */
@Composable
private fun RowScope.Gap() = Spacer(Modifier.weight(1f, fill = false).width(playerSizes().betweenButtons))

/** The last episode has none, but its place stays, so that Play is in the middle */
@Composable
private fun NextButton(now: NowPlaying, play: (ItemId) -> Unit) {
    val size = playerSizes().episode
    val next = now.next ?: return Spacer(Modifier.size(size.button))
    PlayerIcon(Shared.drawable.ic_next, stringResource(Shared.string.player_next), size) { play(next.id) }
}

/** While the film waits for data, the page shows that in its place */
@Composable
private fun PlayOrPause(status: PlayerStatus, press: () -> Unit) {
    val size = playerSizes().play
    when {
        status.isBuffering -> Spacer(Modifier.size(size.button))
        status.isPaused -> PlayerIcon(Shared.drawable.ic_player_play, stringResource(Shared.string.play), size, press)
        else -> PlayerIcon(Shared.drawable.ic_player_pause, stringResource(Shared.string.player_pause), size, press)
    }
}

@Composable
private fun PlayerIcon(icon: Int, says: String, size: IconSize, press: () -> Unit) =
    IconButton(icon, says, press, side = size.button, iconSide = size.icon)

/** An arrow around the seconds of the [interval], which is less than nothing for back */
@Composable
private fun SkipButton(interval: Duration, @PluralsRes says: Int, skip: () -> Unit) {
    val size = playerSizes().skip
    val count = interval.absoluteValue.inWholeSeconds.toInt()
    val name = pluralStringResource(says, count, count)

    Box(Modifier.size(size.button).press(skip).semantics { contentDescription = name }, Alignment.Center) {
        SkipSign(interval, size.icon)
    }
}

/** The number is a part of the picture, so it does not grow with the user's text */
@Composable
fun SkipSign(interval: Duration, side: Dp) = Box(contentAlignment = Alignment.Center) {
    val number = with(LocalDensity.current) { (side * .34f).toSp() }

    Icon(if (interval.isNegative()) R.drawable.ic_skip_back else R.drawable.ic_skip_forward, Colors.Text, Modifier.size(side))
    Label(
        "${interval.absoluteValue.inWholeSeconds}",
        TextStyles.SkipNumber.copy(fontSize = number, lineHeight = number),
        Colors.Text,
        maxLines = 1,
        Modifier.offset(y = side * .03f).clearAndSetSemantics {},
    )
}
