package ephyra.mobile.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ephyra.mobile.R
import ephyra.mobile.components.Option
import ephyra.mobile.components.OptionList
import ephyra.mobile.components.OptionsPanel
import ephyra.mobile.components.divider
import ephyra.mobile.ui.PressLook
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.shared.R as Shared
import ephyra.shared.core.text
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.look.MOVE
import ephyra.shared.settings.Settings
import ephyra.shared.signin.ManageState
import ephyra.shared.texts.place

private val Skips = listOf(5, 10, 15, 20, 30)

@Composable
fun PlaybackLines(settings: Settings, chooseSkip: (Int) -> Unit, choosePlayNext: (Boolean) -> Unit) = Column {
    var skips by remember { mutableStateOf(false) }

    Line(stringResource(R.string.settings_skip), stringResource(R.string.settings_skip_detail), { skips = true }) {
        Box {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(seconds(settings.skipSeconds), TextStyles.SettingValue, Colors.Secondary, lines = 1)
                Icon(Shared.drawable.ic_right, Colors.Secondary, Modifier.size(17.dp))
            }
            OptionsPanel(skips, skipOptions(settings.skipSeconds, chooseSkip)) { skips = false }
        }
    }
    Line(
        stringResource(R.string.settings_play_next),
        stringResource(R.string.settings_play_next_detail),
        { choosePlayNext(!settings.playNext) },
        Modifier.semantics { toggleableState = ToggleableState(settings.playNext) }.drawBehind { divider() },
        role = Role.Switch,
    ) { Switch(settings.playNext) }
}

@Composable
private fun skipOptions(current: Int, choose: (Int) -> Unit) = OptionList(
    stringResource(R.string.settings_skip),
    Skips.map { Option(seconds(it)) },
    selected = Skips.indexOf(current),
    choose = { choose(Skips[it]) },
)

@Composable
private fun seconds(count: Int) = pluralStringResource(R.plurals.settings_seconds, count, count)

@Composable
fun AccountLines(user: ManageState, switchUser: () -> Unit, changeServer: () -> Unit, signOut: () -> Unit) = Column {
    val account = user.account

    Line(
        stringResource(R.string.settings_switch_user),
        account?.let { stringResource(R.string.settings_signed_in, it.name) },
        switchUser,
        icon = R.drawable.ic_user,
    ) { Leads() }
    Line(
        stringResource(R.string.settings_change_server),
        account?.let { "${it.server.name} · ${it.server.place()}" },
        changeServer,
        Modifier.drawBehind { divider() },
        icon = Shared.drawable.ic_server,
    ) { Leads() }
    Line(
        stringResource(Shared.string.manage_sign_out),
        user.problem?.let { stringResource(it.text()) },
        signOut,
        Modifier.drawBehind { divider() },
        icon = R.drawable.ic_sign_out,
    ) {}
}

/** One setting, or a way out of the page. [end] is what it is set to */
@Composable
private fun Line(
    title: String,
    detail: String?,
    press: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    role: Role = Role.Button,
    end: @Composable () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().press(press, PressLook.Line, role).heightIn(min = 64.dp).padding(vertical = 10.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, Colors.Secondary, Modifier.size(22.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Label(title, TextStyles.SettingName, Colors.Text)
            if (detail != null) Label(detail, TextStyles.PanelDetail, Colors.Detail)
        }
        end()
    }
}

/** Another page opens */
@Composable
private fun Leads() = Icon(Shared.drawable.ic_right, Colors.Secondary, Modifier.size(17.dp))

/** Only shows it. The whole line is what the user presses */
@Composable
private fun Switch(on: Boolean) {
    val knob by animateDpAsState(if (on) 23.dp else 3.dp, tween(MOVE), label = "switch")

    Box(Modifier.size(50.dp, 30.dp).background(if (on) Colors.Accent else Colors.SwitchOff, CircleShape), Alignment.CenterStart) {
        Spacer(Modifier.offset { IntOffset(knob.roundToPx(), 0) }.size(24.dp).background(if (on) Colors.OnSwitch else Colors.Label, CircleShape))
    }
}
