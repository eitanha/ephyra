package ephyra.shared.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/** Leaves the page by itself, once it has what it was opened for */
@Composable
fun <T : Any> WhenDone(result: T?, leave: (T) -> Unit) {
    val latest by rememberUpdatedState(leave)

    LaunchedEffect(result) {
        if (result != null) latest(result)
    }
}
