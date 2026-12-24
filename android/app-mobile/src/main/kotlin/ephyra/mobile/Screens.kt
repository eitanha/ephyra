package ephyra.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ephyra.mobile.components.GlassButton
import ephyra.shared.look.Colors
import ephyra.shared.session.SessionViewModel

/** Everything a signed-in user sees. So far only who they are */
@Composable
fun Screens(user: SessionViewModel, switchUser: () -> Unit) {
    val viewer by user.viewer.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize().background(Colors.Ground), Alignment.Center) {
        viewer.value?.let { GlassButton(it.account.name, switchUser) }
    }
}
