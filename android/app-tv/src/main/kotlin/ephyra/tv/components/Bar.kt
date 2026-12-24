package ephyra.tv.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Kind
import ephyra.core.Server
import ephyra.shared.core.UiState
import ephyra.shared.home.Home
import ephyra.shared.session.Viewer
import ephyra.tv.R
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Icon
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.entersAt

/** The pages that the bar leads to */
enum class Tab(@StringRes val title: Int) {
    Home(R.string.bar_home),
    Movies(R.string.bar_movies),
    Shows(R.string.bar_shows),
}

/** The page of the bar that items of this kind belong to */
fun Kind.tab() = if (this == Kind.MOVIE) Tab.Movies else Tab.Shows

/**
 * The top of every main page: who is watching, the pages, and the server. The remote always comes in at the [current] page, which is
 * null until it is known. [down] is what is under it.
 */
@Composable
fun Bar(
    viewer: UiState<Viewer>,
    current: Tab?,
    goTo: (Tab) -> Unit,
    switchUser: () -> Unit,
    down: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val here = remember { FocusRequester() }

    Row(
        modifier.padding(horizontal = 48.dp).padding(top = 24.dp).fillMaxWidth().height(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.entersAt(here), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
            Box(Modifier.width(30.dp)) { // Always there, so that nothing moves when the user is known
                viewer.value?.let { User(it, switchUser, Modifier.focusProperties { this.down = down }) }
            }
            Tab.entries.forEach { tab ->
                val start = if (tab == (current ?: Tab.Home)) Modifier.focusRequester(here) else Modifier
                BarTab(tab, tab == current, { goTo(tab) }, start.focusProperties { this.down = down })
            }
        }
        Spacer(Modifier.weight(1f))
        viewer.value?.let { ServerName(it.account.server, offline = viewer.error != null) }
    }
}

@Composable
private fun User(viewer: Viewer, switchUser: () -> Unit, modifier: Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val name = stringResource(R.string.bar_switch_user, viewer.account.name)

    Avatar(
        viewer.account,
        viewer.place,
        AvatarSize.Bar,
        modifier
            .drawBehind { if (focused) inset(-3.dp.toPx()) { ring() } }
            .clickable(remote, indication = null, role = Role.Button, onClick = switchUser)
            .clearAndSetSemantics { contentDescription = name },
    )
}

@Composable
private fun BarTab(tab: Tab, current: Boolean, open: () -> Unit, modifier: Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val bright = current || focused

    Box(
        modifier
            .height(28.dp)
            .drawBehind {
                if (current) line()
                if (focused) ring()
            }
            .clickable(remote, indication = null, role = Role.Tab, onClick = open)
            .semantics { selected = current }
            .padding(horizontal = 10.dp),
        Alignment.Center,
    ) {
        Label(
            stringResource(tab.title),
            if (bright) TextStyles.CurrentTab else TextStyles.Tab,
            if (bright) Colors.Focus else Colors.Secondary,
            lines = 1,
        )
    }
}

@Composable
private fun ServerName(server: Server, offline: Boolean) {
    val text = stringResource(if (offline) R.string.bar_server_offline else R.string.bar_server, server.name)
    val dot = if (offline) Colors.Detail else Colors.Accent

    Row(
        Modifier.clearAndSetSemantics { contentDescription = text },
        Arrangement.spacedBy(7.dp),
        Alignment.CenterVertically,
    ) {
        Icon(R.drawable.ic_server, Colors.Label, Modifier.drawWithContent { withDot(dot) })
        Label(server.name, TextStyles.ServerName, Colors.Label, lines = 1)
    }
}

/** Under the page that is open */
private fun DrawScope.line() {
    val at = Offset(10.dp.toPx(), size.height - 3.5.dp.toPx())
    drawRoundRect(Colors.Accent, at, Size(size.width - 2 * at.x, 1.5.dp.toPx()), CornerRadius(1.dp.toPx()))
}

private fun DrawScope.ring() {
    val line = 1.5.dp.toPx()
    inset(line / 2) { drawRoundRect(Colors.Focus, cornerRadius = CornerRadius(size.height / 2), style = Stroke(line)) }
}

private fun ContentDrawScope.withDot(color: Color) {
    val middle = Offset(size.width, size.height)

    drawContent()
    drawCircle(Colors.Ground, 3.5.dp.toPx(), middle)
    drawCircle(color, 2.5.dp.toPx(), middle)
}
