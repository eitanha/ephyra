package ephyra.mobile.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.isWide
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.shared.ui.theme.moveSpec

/**
 * What opens for a button, in whose box it has to be: from the bottom of a phone, and next to the button on a wide screen. Back and a
 * tap beside it close it. The [content] scrolls when it does not fit.
 */
@Composable
fun Panel(open: Boolean, title: String, detail: String?, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = open
    if (!shown.currentState && !open) return

    if (isWide()) {
        Popover(shown, close, title, detail, content)
    } else {
        Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Sheet(shown, close, title, detail, content)
        }
    }
}

@Composable
private fun PanelTitle(title: String, detail: String?, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Label(title, TextStyles.PanelTitle, Colors.Text, maxLines = 1, Modifier.weight(1f).alignByBaseline().semantics { heading() })
        if (detail != null) Label(detail, TextStyles.PanelDetail, Colors.Detail, maxLines = 1, Modifier.alignByBaseline())
    }
}

private val SheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

/** A [SheetFrame] with a title, which scrolls when it does not fit */
@Composable
fun Sheet(
    shown: MutableTransitionState<Boolean>,
    close: () -> Unit,
    title: String,
    detail: String?,
    content: @Composable ColumnScope.() -> Unit,
) = SheetFrame(shown, close, maxWidth = 560.dp, header = { PanelTitle(title, detail, Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp)) }) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), content = content)
}

/** Comes up from the bottom of what it is in. It can be pulled down by its [header], which does not scroll */
@Composable
fun SheetFrame(
    shown: MutableTransitionState<Boolean>,
    close: () -> Unit,
    maxWidth: Dp = Dp.Unspecified,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    var pulled by remember { mutableFloatStateOf(0f) }
    val enough = with(LocalDensity.current) { 80.dp.toPx() }
    val pull = rememberDraggableState { pulled = (pulled + it).coerceAtLeast(0f) }
    val letGo = { if (pulled > enough) close() else pulled = 0f }

    Beside(close) {
        AnimatedVisibility(
            shown,
            Modifier.align(Alignment.BottomCenter).statusBarsPadding(),
            slideInVertically(moveSpec(FastOutSlowInEasing)) { it },
            slideOutVertically(moveSpec(FastOutSlowInEasing)) { it },
        ) {
            Column(
                Modifier
                    .graphicsLayer { translationY = pulled }
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .background(Colors.Panel, SheetShape)
                    .border(1.dp, Colors.PanelLine, SheetShape)
                    .pointerInput(Unit) {} // Keeps the taps on it
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 10.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().draggable(pull, Orientation.Vertical, onDragStopped = { letGo() }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.padding(top = 10.dp, bottom = 16.dp).size(36.dp, 4.dp).background(Colors.Grabber, CircleShape))
                    header()
                }
                content()
            }
        }
    }
}

/** A tap beside the [panel] closes it. What takes that tap lies behind the panel and not around it, or it would get those on the panel too */
@Composable
fun Beside(close: () -> Unit, panel: @Composable BoxScope.() -> Unit) = Box(Modifier.fillMaxSize()) {
    Spacer(Modifier.fillMaxSize().pointerInput(close) { detectTapGestures { close() } })
    panel()
}

private val PopoverShape = RoundedCornerShape(12.dp)

@Composable
private fun Popover(
    shown: MutableTransitionState<Boolean>,
    close: () -> Unit,
    title: String,
    detail: String?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val place = with(LocalDensity.current) { remember { NextToButton(12.dp.roundToPx(), 16.dp.roundToPx()) } }

    Popup(place, close, PopupProperties(focusable = shown.targetState)) {
        AnimatedVisibility(shown, enter = fadeIn(moveSpec(FastOutSlowInEasing)), exit = fadeOut(moveSpec(FastOutSlowInEasing))) {
            PopoverCard(title, detail, content)
        }
    }
}

/** What a wide screen has in place of a sheet */
@Composable
fun PopoverCard(title: String, detail: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .width(340.dp)
            .heightIn(max = 420.dp)
            .background(Colors.Panel, PopoverShape)
            .border(1.dp, Colors.PanelLine, PopoverShape)
            .pointerInput(Unit) {} // Keeps the taps on it
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 6.dp),
    ) {
        PanelTitle(title, detail, Modifier.padding(bottom = 12.dp))
        Column(Modifier.verticalScroll(rememberScrollState()), content = content)
    }
}

/** Above the button where that fits, and otherwise below it. Always whole on the screen, away from its edges by a [margin] */
private class NextToButton(private val gap: Int, private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val above = anchorBounds.top - gap - popupContentSize.height
        val top = if (above >= margin) above else anchorBounds.bottom + gap
        return IntOffset(
            anchorBounds.left.coerceIn(margin, maxOf(margin, windowSize.width - margin - popupContentSize.width)),
            top.coerceIn(margin, maxOf(margin, windowSize.height - margin - popupContentSize.height)),
        )
    }
}
