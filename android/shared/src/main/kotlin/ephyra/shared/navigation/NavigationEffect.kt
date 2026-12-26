package ephyra.shared.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/** Goes on by itself once the page has the [result] it was opened for */
@Composable
fun <T : Any> NavigationEffect(result: T?, navigate: (T) -> Unit) {
    val latest by rememberUpdatedState(navigate)

    LaunchedEffect(result) {
        if (result != null) latest(result)
    }
}
