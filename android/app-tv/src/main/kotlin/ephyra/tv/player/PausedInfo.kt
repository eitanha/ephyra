package ephyra.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.LabeledTitleLogo
import ephyra.shared.ui.format.ItemFormatter
import ephyra.shared.ui.theme.Colors
import ephyra.tv.R
import ephyra.tv.ui.TextStyles

private val LogoSize = DpSize(360.dp, 140.dp)
private val Space = 16.dp

/** Enough for "Paused" above the highest logo, so that what is below never moves */
private val NameHeight = 20.dp + Space + LogoSize.height

/** What the film is, while it is paused. It comes and goes with the controls */
@Composable
fun PausedInfo(item: Item) {
    val resources = LocalResources.current
    val episode = remember(item, resources) { ItemFormatter(resources).episodeNumber(item) }

    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(
                0f to Colors.Film.copy(alpha = .8f),
                .3f to Colors.Film.copy(alpha = .55f),
                .62f to Color.Transparent,
            ),
        ),
    ) {
        Column(Modifier.padding(start = 48.dp, top = 128.dp).width(380.dp), Arrangement.spacedBy(Space)) {
            Box(Modifier.heightIn(min = NameHeight), Alignment.BottomStart) {
                LabeledTitleLogo(item.seriesName ?: item.name, item.logo, LogoSize, TextStyles.FeaturedTitle, Space) {
                    Label(stringResource(R.string.player_paused), TextStyles.Paused, Colors.Secondary, maxLines = 1)
                }
            }
            if (episode != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Label(episode, TextStyles.Paused, Colors.Secondary, maxLines = 1)
                    Label(item.name, TextStyles.PausedEpisode, Colors.Text, maxLines = 2)
                }
            }
        }
    }
}
