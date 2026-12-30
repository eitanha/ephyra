package ephyra.mobile.details

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.pressLine
import ephyra.shared.ui.theme.Colors
import ephyra.shared.ui.theme.moveSpec

private const val MAX_LINES = 4
private val AroundText = PaddingValues(10.dp, 6.dp)

/** The room it has at least, also when there is less to show */
@Composable
fun overviewHeight() = heightOf(TextStyles.Body) * MAX_LINES

/** What a title is about, on a phone. A long one ends in "…" until it [is open][isOpen]. A tap on it calls [toggle] */
@Composable
fun Overview(text: String?, isOpen: Boolean, toggle: () -> Unit) = Box(Modifier.heightIn(min = overviewHeight())) {
    var isLong by remember { mutableStateOf(false) }

    if (text != null) BasicText(
        text,
        (if (isLong) Modifier.pressLine(toggle, beyond = AroundText) else Modifier).animateContentSize(moveSpec()),
        TextStyles.Body,
        onTextLayout = { isLong = it.hasVisualOverflow || it.lineCount > MAX_LINES },
        overflow = TextOverflow.Ellipsis,
        maxLines = if (isOpen) Int.MAX_VALUE else MAX_LINES,
        color = { Colors.Description },
    )
}
