package ephyra.mobile.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ephyra.core.Server
import ephyra.mobile.R
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.press
import ephyra.shared.R as Shared
import ephyra.shared.features.CurrentUser
import ephyra.shared.features.Tab
import ephyra.shared.features.UiState
import ephyra.shared.ui.components.Avatar
import ephyra.shared.ui.components.AvatarSize
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

private val PhoneAvatar = AvatarSize(32.dp, TextStyles.BarLetter)
private val TabletAvatar = AvatarSize(36.dp, TextStyles.LargeBarLetter)

/**
 * The top of every main page: the server, the pages, Search and who is watching. In one line where there is room. [current] is null on
 * a page that no tab leads to.
 */
@Composable
fun Bar(viewer: UiState<CurrentUser>, current: Tab?, searching: Boolean, goTo: (Tab) -> Unit, search: () -> Unit, user: () -> Unit) {
    when {
        isWide() -> Row(
            Modifier.fillMaxWidth().fillMaxHeight(),
            Arrangement.spacedBy(28.dp),
            Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
                ServerName(viewer, Modifier.weight(1f, fill = false).widthIn(max = 200.dp)) // A long one gives way to the tabs
                Tabs(current, goTo)
            }
            Buttons(viewer, searching, search, user)
        }

        else -> Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp)) {
            Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                ServerName(viewer, Modifier.weight(1f))
                Buttons(viewer, searching, search, user)
            }
            Tabs(current, goTo)
        }
    }
}

/** Empty until it is known, so that nothing moves then */
@Composable
private fun ServerName(viewer: UiState<CurrentUser>, modifier: Modifier) {
    Box(modifier) { viewer.value?.let { ServerName(it.account.server, offline = viewer.error != null) } }
}

@Composable
private fun ServerName(server: Server, offline: Boolean) {
    val text = stringResource(if (offline) Shared.string.bar_server_offline else Shared.string.bar_server, server.name)

    Row(
        Modifier.clearAndSetSemantics { contentDescription = text },
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), Alignment.Center) { ServerIcon(answers = !offline, modifier = Modifier.size(18.dp)) }
        Label(server.name, TextStyles.BarServer, Colors.Text, maxLines = 1)
    }
}

@Composable
private fun Tabs(current: Tab?, goTo: (Tab) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        Tab.entries.forEach { tab -> BarTab(tab, tab == current) { goTo(tab) } }
    }
}

@Composable
private fun BarTab(tab: Tab, current: Boolean, open: () -> Unit) {
    val wide = isWide()
    val height: Dp = if (wide) 44.dp else 36.dp
    val place = remember { BringIntoViewRequester() }

    LaunchedEffect(current) { if (current) place.bringIntoView() } // With large text there is not room for all of them
    Box(
        Modifier
            .bringIntoViewRequester(place)
            .height(height)
            .press(open, role = Role.Tab)
            .semantics { selected = current }
            .then(if (current) Modifier.glass(on = true) else Modifier)
            .padding(horizontal = if (wide) 20.dp else 16.dp),
        Alignment.Center,
    ) {
        val style = if (wide) TextStyles.LargeBarTab else TextStyles.BarTab
        Label(stringResource(tab.title), style, if (current) Colors.OnText else Colors.Secondary, maxLines = 1)
    }
}

@Composable
private fun Buttons(viewer: UiState<CurrentUser>, searching: Boolean, search: () -> Unit, user: () -> Unit) {
    val (side, avatar) = if (isWide()) 48.dp to TabletAvatar else 44.dp to PhoneAvatar

    Row(horizontalArrangement = Arrangement.spacedBy(if (isWide()) 8.dp else 4.dp)) {
        IconButton(R.drawable.ic_search, stringResource(R.string.bar_search), search, if (searching) Modifier.glass(on = true) else Modifier, side, iconSide = 20.dp)
        Box(Modifier.size(side), Alignment.Center) { viewer.value?.let { User(it, avatar, user) } }
    }
}

@Composable
private fun User(viewer: CurrentUser, avatar: AvatarSize, press: () -> Unit) {
    val name = stringResource(R.string.bar_user, viewer.account.name)

    Box(Modifier.size(48.dp).press(press).clearAndSetSemantics { contentDescription = name }, Alignment.Center) {
        Avatar(viewer.account, viewer.index, avatar)
    }
}
