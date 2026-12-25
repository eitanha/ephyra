package ephyra.tv.signin

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ephyra.shared.R as Shared
import ephyra.tv.R
import ephyra.tv.components.ButtonSize
import ephyra.tv.components.GlassButton

/** Leads to the page of a user or a server. It is next to them, and only screen readers have to be told their [name] */
@Composable
fun Manage(name: String, modifier: Modifier = Modifier, manage: () -> Unit) {
    val whom = stringResource(R.string.manage_name, name)

    GlassButton(
        stringResource(Shared.string.users_manage),
        manage,
        Shared.drawable.ic_edit,
        ButtonSize.Small,
        modifier.semantics { contentDescription = whom },
    )
}
