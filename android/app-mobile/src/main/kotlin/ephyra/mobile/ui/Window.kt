package ephyra.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** How big the app is on the screen */
@Composable
fun windowSize() = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.let { DpSize(it.width.toDp(), it.height.toDp()) } }

/** Whether there is room for the design's tablet layout. A phone on its side has it too, and a small window on a tablet has not */
@Composable
fun isWide() = windowSize().isWide

val DpSize.isWide get() = width >= 600.dp
