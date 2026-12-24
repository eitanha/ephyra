package ephyra.tv.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ephyra.tv.R
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Icon

/** On the card of something that is watched */
@Composable
fun Watched(modifier: Modifier = Modifier) {
    val name = stringResource(R.string.details_watched)

    Box(
        modifier.size(15.dp).drawBehind { drawCircle(Colors.Primary) }.semantics { contentDescription = name },
        Alignment.Center,
    ) {
        Icon(R.drawable.ic_check, Colors.OnPrimary, Modifier.size(9.dp))
    }
}
