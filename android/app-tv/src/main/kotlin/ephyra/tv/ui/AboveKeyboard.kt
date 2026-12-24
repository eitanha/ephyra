package ephyra.tv.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Moves a form up while the keyboard is open, so that its last field stays in view.
 *
 * A TV's keyboard floats over the lower half of the screen and says that it has no height, so Android moves nothing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Modifier.aboveKeyboard(): Modifier = if (WindowInsets.isImeVisible) offset(y = (-64).dp) else this
