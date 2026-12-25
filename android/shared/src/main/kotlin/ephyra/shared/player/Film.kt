@file:OptIn(UnstableApi::class)

package ephyra.shared.player

import android.graphics.Color
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.isInvisible
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView

/**
 * The picture, with the subtitles that belong to a place in it: the [styled] ones, and those that are pictures themselves. While the user
 * is [seeking] there are none, since the preview shows another moment
 */
@Composable
fun Film(player: Player, styled: StyledSubtitles, playing: Boolean, seeking: Boolean, modifier: Modifier = Modifier) = AndroidView(
    factory = { context ->
        PlayerView(context).apply {
            useController = false
            this.player = player
            subtitleView?.setStyle(NoText)
            subtitleView?.setApplyEmbeddedStyles(false)
            subtitleView?.addView(styled.view(context, player))
        }
    },
    modifier,
    onRelease = { it.player = null },
    update = {
        it.keepScreenOn = playing // Otherwise the screen goes off, or shows its screen saver
        it.subtitleView?.isInvisible = seeking
    },
)

/** Media3 gets the texts of [PlainSubtitles] as well, and draws them where nobody sees them */
private val NoText =
    CaptionStyleCompat(Color.TRANSPARENT, Color.TRANSPARENT, Color.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_NONE, Color.TRANSPARENT, null)
