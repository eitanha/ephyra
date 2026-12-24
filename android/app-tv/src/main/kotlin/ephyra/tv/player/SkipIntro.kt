package ephyra.tv.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.look.MOVE
import ephyra.shared.look.Move
import ephyra.shared.look.fade
import ephyra.tv.R
import ephyra.tv.components.pill
import ephyra.tv.ui.TextStyles

/** Shows when the intro starts, also without the controls. It makes room for them, so it is never over the bar */
@Composable
fun SkipIntro(controls: ControlsState, modifier: Modifier = Modifier) {
    val bottom by animateDpAsState(if (controls.shown) 148.dp else 36.dp, tween(MOVE, easing = Move))

    AnimatedVisibility(
        controls.offersSkip,
        modifier.offset { IntOffset(0, -bottom.roundToPx()) }.padding(end = 40.dp),
        enter = fadeIn(fade()),
        exit = fadeOut(fade()),
    ) {
        SkipButton(controls)
    }
}

/** Without the controls OK always means this button, so it looks as if it has the focus */
@Composable
private fun SkipButton(controls: ControlsState) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val lit = focused || !controls.shown

    Row(
        Modifier
            .focusRequester(controls.skipButton)
            .onFocusChanged { controls.onSkip = it.isFocused }
            .focusProperties {
                up = controls.exitButton
                down = controls.bar
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }
            .height(40.dp)
            .drawBehind {
                if (lit) inset(-2.dp.toPx()) { pill(Colors.FocusHalo) }
                pill(Colors.Primary)
            }
            .clickable(remote, indication = null, role = Role.Button, onClick = controls::skipIntro)
            .padding(horizontal = 22.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Icon(R.drawable.ic_skip, Colors.OnPrimary)
        Label(stringResource(Shared.string.player_skip_intro), TextStyles.PlayerButton, Colors.OnPrimary, lines = 1)
    }
}
