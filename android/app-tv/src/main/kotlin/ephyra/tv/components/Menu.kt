package ephyra.tv.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.texts.line
import ephyra.tv.R
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.startFocus

private val Margin = 24.dp

/** One choice in a [Menu] */
data class MenuLine(val text: String, val detail: String? = null)

/** Choices next to the button that [opens][open] them, with the remote on the one that is [selected]. Choosing closes it */
@Composable
fun Menu(
    open: Boolean,
    title: String,
    detail: String,
    lines: List<MenuLine>,
    selected: Int,
    choose: (Int) -> Unit,
    close: () -> Unit,
    atRight: Boolean = false,
) {
    Panel(open, title, detail, close, atRight) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            lines.forEachIndexed { index, line ->
                val start = if (index == maxOf(0, selected)) Modifier.startFocus() else Modifier
                val pick = { choose(index); close() }
                Choice(line, index == selected, pick, start)
            }
        }
    }
}

/**
 * What opens above a button, from its left side, or to its right side when the button is [atRight]. One that does not fit moves
 * over the button, and one that is taller than the screen scrolls. Back closes it.
 */
@Composable
fun Panel(open: Boolean, title: String, detail: String, close: () -> Unit, atRight: Boolean = false, content: @Composable () -> Unit) {
    val place = with(LocalDensity.current) { remember(atRight) { AboveButton(atRight, 8.dp.roundToPx(), Margin.roundToPx()) } }

    FadingPopup(open, place, close) {
        Column(
            Modifier
                .heightIn(max = 540.dp - Margin * 2)
                .width(280.dp)
                .background(Colors.Panel, RoundedCornerShape(10.dp))
                .border(.5.dp, Colors.PanelLine, RoundedCornerShape(10.dp))
                .padding(10.dp, 12.dp, 10.dp, 10.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.padding(horizontal = 10.dp)) {
                Label(title, TextStyles.MenuTitle, Colors.Text, lines = 1, modifier = Modifier.weight(1f).alignByBaseline())
                Label(detail, TextStyles.MenuDetail, Colors.Detail, lines = 1, modifier = Modifier.alignByBaseline())
            }
            Box(Modifier.verticalScroll(rememberScrollState())) { content() }
        }
    }
}

@Composable
private fun Choice(line: MenuLine, selected: Boolean, choose: () -> Unit, modifier: Modifier) {
    val remote = remember { MutableInteractionSource() }
    val focused by remote.collectIsFocusedAsState()

    Row(
        modifier
            .fillMaxWidth()
            .height(if (line.detail == null) 36.dp else 44.dp)
            .drawBehind { if (focused) focusedLine() }
            .clickable(remote, indication = null, role = Role.RadioButton, onClick = choose)
            .semantics { this.selected = selected }
            .padding(horizontal = 10.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Label(line.text, TextStyles.MenuLine, Colors.Text, lines = 1)
            line.detail?.let { Label(it, TextStyles.CardLine, Colors.Secondary, lines = 1) }
        }
        if (selected) Selected()
    }
}

@Composable
private fun Selected() {
    Row(
        Modifier.drawBehind { glass(on = true) }.padding(6.dp, 3.dp, 9.dp, 3.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        Icon(R.drawable.ic_check, Colors.OnText, Modifier.size(10.dp))
        Label(stringResource(Shared.string.menu_selected), TextStyles.MenuSelected, Colors.OnText, lines = 1)
    }
}

/** A line of a list with the remote on it */
internal fun DrawScope.focusedLine(round: Dp = 7.dp) {
    val corner = CornerRadius(round.toPx())
    val line = 1.5.dp.toPx()
    drawRoundRect(Colors.PanelFocus, cornerRadius = corner)
    inset(line / 2) { drawRoundRect(Colors.Focus, cornerRadius = corner, style = Stroke(line)) }
}

private class AboveButton(private val atRight: Boolean, private val gap: Int, private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val top = anchorBounds.top - gap - popupContentSize.height
        val left = if (atRight) anchorBounds.right - popupContentSize.width else anchorBounds.left
        return IntOffset(
            left.coerceIn(margin, maxOf(margin, windowSize.width - margin - popupContentSize.width)),
            top.coerceIn(margin, maxOf(margin, windowSize.height - margin - popupContentSize.height)),
        )
    }
}
