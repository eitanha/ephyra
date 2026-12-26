package ephyra.mobile.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.mobile.R
import ephyra.mobile.components.BarPage
import ephyra.mobile.components.TITLE_BAR
import ephyra.mobile.components.TitleBar
import ephyra.mobile.ui.LineShape
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.pageEdges
import ephyra.mobile.ui.press
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.features.settings.SettingsViewModel
import ephyra.shared.features.signin.ManageUserViewModel
import ephyra.shared.navigation.NavigationEffect
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

/** What the settings are about */
private enum class Group(@StringRes val title: Int, @DrawableRes val icon: Int) {
    Playback(R.string.settings_playback, Shared.drawable.ic_play),
    Account(R.string.settings_account, R.drawable.ic_user),
}

/** The settings of the app, and the way to another user. A phone has all of them in one list, and a wide screen one group at a time */
@Composable
fun SettingsScreen(
    settings: SettingsViewModel,
    account: ManageUserViewModel,
    bar: @Composable () -> Unit,
    switchUser: () -> Unit,
    back: () -> Unit,
) {
    val chosen by settings.settings.collectAsStateWithLifecycle()
    val user by account.state.collectAsStateWithLifecycle()

    var group by rememberSaveable { mutableStateOf(Group.Playback) } // The one that a wide screen shows

    NavigationEffect(user.takeIf { it.isSignedOut }) { switchUser() }

    val lines: @Composable (Group) -> Unit = { group ->
        when (group) {
            Group.Playback -> chosen?.let { PlaybackLines(it, settings::setSkipInterval, settings::setAutoplayEnabled) }
            Group.Account -> AccountLines(user, switchUser, account::signOut)
        }
    }

    if (isWide()) {
        BarPage(bar, shows = group) { WideContent(group, choose = { group = it }, lines) }
    } else {
        BarPage({ TitleBar(stringResource(R.string.settings_title), back) }, TITLE_BAR) { PhoneContent(lines) }
    }
}

@Composable
private fun PhoneContent(lines: @Composable (Group) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageEdges(TITLE_BAR + 8.dp)), Arrangement.spacedBy(28.dp)) {
        for (group in Group.entries) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(stringResource(group.title), TextStyles.GroupTitle, Colors.Detail, maxLines = 1, Modifier.semantics { heading() })
            lines(group)
        }
    }
}

@Composable
private fun WideContent(current: Group, choose: (Group) -> Unit, lines: @Composable (Group) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageEdges(sizes().bar + 28.dp)), Arrangement.spacedBy(28.dp)) {
        Label(stringResource(R.string.settings_title), TextStyles.LargePageTitle, Colors.Text, maxLines = 1, Modifier.semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
            Column(Modifier.width(220.dp), Arrangement.spacedBy(4.dp)) {
                for (group in Group.entries) GroupTab(group, group == current) { choose(group) }
            }
            Column(Modifier.weight(1f, fill = false).widthIn(max = 800.dp), Arrangement.spacedBy(8.dp)) {
                Label(stringResource(current.title), TextStyles.LargeSectionTitle, Colors.Text, maxLines = 1, Modifier.semantics { heading() })
                lines(current)
            }
        }
    }
}

@Composable
private fun GroupTab(group: Group, current: Boolean, choose: () -> Unit) {
    val color = if (current) Colors.OnText else Colors.Secondary
    val look = if (current) Modifier.background(Colors.On, LineShape).border(1.dp, Colors.OnLine, LineShape) else Modifier

    Row(
        Modifier
            .fillMaxWidth()
            .press(choose, LineShape, role = Role.Tab)
            .semantics { selected = current }
            .then(look)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(group.icon, color, Modifier.size(22.dp))
        Label(stringResource(group.title), TextStyles.SettingName, color, maxLines = 1)
    }
}
