package ephyra.mobile.signin

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.core.Account
import ephyra.mobile.R
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.press
import ephyra.mobile.ui.ripple
import ephyra.shared.R as Shared
import ephyra.shared.ui.components.Avatar
import ephyra.shared.ui.components.AvatarSize
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors

/** Of a user on Who's watching and on their own page */
val LargeAvatar = AvatarSize(104.dp, TextStyles.AvatarLetter)

/** Someone who can be watching. With a pencil when a tap leads to [managing] them */
@Composable
fun User(account: Account, place: Int, managing: Boolean, press: () -> Unit) {
    val edit = stringResource(R.string.users_edit, account.name, account.server.name)

    Tile(account.name, account.server.name, press, if (managing) Modifier.semantics { contentDescription = edit } else Modifier) {
        Avatar(account, place, LargeAvatar)
        if (managing) Pencil()
    }
}

@Composable
private fun Pencil() {
    Box(Modifier.fillMaxSize().background(Colors.EdgeScrim, CircleShape), Alignment.Center) {
        Icon(Shared.drawable.ic_edit, Colors.Text, Modifier.size(26.dp))
    }
}

@Composable
fun AddUser(add: () -> Unit) {
    Tile(stringResource(Shared.string.users_add), server = null, add) {
        Box(Modifier.fillMaxSize().drawBehind { dashes() }, Alignment.Center) {
            Icon(Shared.drawable.ic_add, Colors.Secondary, Modifier.size(26.dp))
        }
    }
}

/** A circle with a name below it */
@Composable
private fun Tile(name: String, server: String?, press: () -> Unit, modifier: Modifier = Modifier, circle: @Composable () -> Unit) {
    val touch = remember { MutableInteractionSource() }

    Column(
        modifier.width(140.dp).press(press, touch),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(LargeAvatar.side).ripple(touch, CircleShape)) { circle() }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Label(name, TextStyles.UserName, if (server == null) Colors.Label else Colors.Text, maxLines = 1)
            if (server != null) Label(server, TextStyles.UserServer, Colors.Faint, maxLines = 1)
        }
    }
}

private fun DrawScope.dashes() {
    val line = 1.5.dp.toPx()
    val dash = PathEffect.dashPathEffect(floatArrayOf(line * 3, line * 2.5f))

    drawCircle(Colors.AddUser)
    drawCircle(Colors.AddUserLine, (size.minDimension - line) / 2, style = Stroke(line, pathEffect = dash))
}
