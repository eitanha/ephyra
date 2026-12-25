package ephyra.shared.player

import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.isInvisible
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView

/** Where subtitles are when nothing is under them, as a part of the height */
@OptIn(UnstableApi::class)
const val LOW_SUBTITLES = SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION

/** Media3's picture and subtitles. [under] is the part of the height that stays free below the subtitles, and null hides them */
@OptIn(UnstableApi::class)
@Composable
fun Film(player: Player, playing: Boolean, under: Float?, modifier: Modifier = Modifier) = AndroidView(
    factory = { context ->
        PlayerView(context).apply {
            useController = false
            this.player = player
        }
    },
    modifier,
    onRelease = { it.player = null },
    update = {
        it.keepScreenOn = playing // Otherwise the screen goes off, or shows its screen saver
        it.subtitleView?.isInvisible = under == null
        if (under != null) it.subtitleView?.setBottomPaddingFraction(under)
    },
)
