package ephyra.tv

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import ephyra.shared.core.Servers
import ephyra.shared.signin.AddServerViewModel
import ephyra.tv.signin.AddServerScreen

/** Creates every screen with what it needs */
@Composable
fun Screens(servers: Servers, leave: () -> Unit) {
    AddServerScreen(viewModel { AddServerViewModel(servers) }, cancel = leave)
}
