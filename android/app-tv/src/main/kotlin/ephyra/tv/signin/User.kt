package ephyra.tv.signin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Account
import ephyra.shared.R as Shared
import ephyra.shared.look.Avatar
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.tv.R
import ephyra.tv.components.AvatarSizes
import ephyra.tv.components.ButtonSize
import ephyra.tv.components.GlassButton
import ephyra.tv.ui.TextStyles

/** Someone who can be watching. "Manage" shows below them while the remote is here */
@Composable
fun User(
    account: Account,
    place: Int,
    open: (Account) -> Unit,
    manage: (Account) -> Unit,
    modifier: Modifier = Modifier,
) {
    var here by remember { mutableStateOf(false) }

    Column(
        Modifier.onFocusChanged { here = it.hasFocus },
        Arrangement.spacedBy(11.dp),
        Alignment.CenterHorizontally,
    ) {
        Tile(account.name, account.server.name, { open(account) }, modifier) { Avatar(account, place, AvatarSizes.Large, it) }

        Box(Modifier.height(ButtonSize.Small.height)) { // Always there, so that nothing moves when it shows
            if (here) Manage(account, manage)
        }
    }
}

@Composable
fun AddUser(add: () -> Unit, modifier: Modifier = Modifier) {
    Tile(stringResource(Shared.string.users_add), server = null, add, modifier) {
        Box(it.size(92.dp).drawBehind { dashes() }, Alignment.Center) { Icon(Shared.drawable.ic_add, Colors.Secondary) }
    }
}

@Composable
private fun Manage(account: Account, manage: (Account) -> Unit) {
    val whom = stringResource(R.string.users_manage_name, account.name)

    GlassButton(
        stringResource(Shared.string.users_manage),
        press = { manage(account) },
        icon = Shared.drawable.ic_edit,
        size = ButtonSize.Small,
        modifier = Modifier.semantics { contentDescription = whom },
    )
}

/** A circle with a name below it. The circle rises towards the user when it has the focus */
@Composable
private fun Tile(
    name: String,
    server: String?,
    press: () -> Unit,
    modifier: Modifier,
    circle: @Composable (Modifier) -> Unit,
) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()
    val raised = animateFloatAsState(if (focused) 1f else 0f, tween(150))

    Column(
        modifier.clickable(remote, indication = null, role = Role.Button, onClick = press),
        Arrangement.spacedBy(11.dp),
        Alignment.CenterHorizontally,
    ) {
        circle(
            Modifier.graphicsLayer {
                scaleX = 1f + .12f * raised.value
                scaleY = scaleX
                translationY = -5.dp.toPx() * raised.value
            },
        )
        Column(Modifier.widthIn(max = 120.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            Label(name, TextStyles.UserName, if (focused) Colors.Focus else Colors.Label, lines = 1)
            if (server != null) Label(server, TextStyles.Status, Colors.Faint, lines = 1)
        }
    }
}

private fun DrawScope.dashes() {
    val line = 1.dp.toPx()
    val dash = PathEffect.dashPathEffect(floatArrayOf(line * 3, line * 2.5f))

    drawCircle(Colors.AddUser)
    drawCircle(Colors.AddUserLine, (size.minDimension - line) / 2, style = Stroke(line, pathEffect = dash))
}
