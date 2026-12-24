package ephyra.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

/** Whether there is room for the design's tablet layout. A phone on its side has it too, and a small window on a tablet has not */
@Composable
fun isWide() = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() >= 600.dp }
