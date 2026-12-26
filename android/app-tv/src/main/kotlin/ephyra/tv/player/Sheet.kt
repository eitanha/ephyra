package ephyra.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.theme.Colors
import ephyra.tv.components.CardLook
import ephyra.tv.components.FadingPopup
import ephyra.tv.components.SectionTitle
import ephyra.tv.ui.Remote
import ephyra.tv.ui.TextStyles

/** The cards in a sheet, and what is free beside them */
val SheetCard = CardLook(DpSize(200.dp, 112.5.dp))
val SheetMargin = 40.dp

private val Corners = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)

/** Covers the lower part of the film, and darkens the rest */
@Composable
fun Sheet(open: Boolean, close: () -> Unit, content: @Composable (Remote) -> Unit) = FadingPopup(open, WholeScreen, close) {
    val remote = remember { Remote() }

    Box(Modifier.fillMaxSize().background(Colors.Film.copy(alpha = .6f)).onPreviewKeyEvent(remote::watch), Alignment.BottomCenter) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Colors.Panel, Corners)
                .border(.5.dp, Colors.PanelLine, Corners)
                .padding(top = 20.dp, bottom = 28.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            content(remote)
        }
    }
}

/** [name] is what the cards belong to. [choices] are between the two */
@Composable
fun SheetHeader(title: String, name: String, choices: @Composable RowScope.() -> Unit = { Spacer(Modifier.weight(1f)) }) =
    Row(Modifier.height(26.dp).padding(horizontal = SheetMargin), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(title)
        choices()
        Label(name, TextStyles.Status, Colors.Secondary, maxLines = 1)
    }

private object WholeScreen : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset.Zero
}
