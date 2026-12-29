package ephyra.mobile.details

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.pressLine
import ephyra.shared.ui.theme.Colors
import ephyra.shared.ui.theme.moveSpec

private const val MAX_LINES = 4

/** The room it has at least, also when there is less to show */
@Composable
fun overviewHeight() = heightOf(TextStyles.Body) * MAX_LINES

/** What a title is about, on a phone. A long one ends in "…". A tap shows all of it, and another cuts it off again */
@Composable
fun Overview(text: String?) = Box(Modifier.heightIn(min = overviewHeight())) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var isLong by remember { mutableStateOf(false) }

    if (text != null) BasicText(
        text,
        (if (isLong) Modifier.pressLine({ isOpen = !isOpen }) else Modifier).animateContentSize(moveSpec()),
        TextStyles.Body,
        onTextLayout = { isLong = it.hasVisualOverflow || it.lineCount > MAX_LINES },
        overflow = TextOverflow.Ellipsis,
        maxLines = if (isOpen) Int.MAX_VALUE else MAX_LINES,
        color = { Colors.Description },
    )
}
