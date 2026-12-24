package ephyra.tv.home

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.shared.home.Featured
import ephyra.tv.R
import ephyra.tv.components.GlassButton
import ephyra.tv.components.ItemTexts
import ephyra.tv.components.Name
import ephyra.tv.components.PrimaryButton
import ephyra.tv.ui.Colors
import ephyra.tv.ui.Label
import ephyra.tv.ui.TextStyles
import ephyra.tv.ui.rememberParts

private val LogoSize = DpSize(232.dp, 90.dp)

/** What Home opens with. Its buttons are always at the same height, whatever is missing above them */
@Composable
fun Featured(featured: Featured, play: (Item) -> Unit, open: (Item) -> Unit, modifier: Modifier = Modifier) {
    val about = featured.about
    val resources = LocalResources.current
    val items = remember(resources) { ItemTexts(resources) }
    val facts = remember(about, items) { items.facts(about) }

    Column(
        modifier.focusGroup().fillMaxWidth().height(267.dp).padding(start = 48.dp, bottom = 27.dp),
        Arrangement.spacedBy(10.dp, Alignment.Bottom),
    ) {
        Label(stringResource(R.string.home_featured).uppercase(), TextStyles.Eyebrow, Colors.Eyebrow, lines = 1)
        Name(about.name, about.logo, LogoSize, TextStyles.FeaturedTitle, Modifier.width(380.dp))
        if (facts.isNotEmpty()) Label(facts, TextStyles.Facts, Colors.Label, lines = 1)
        about.overview?.let { Label(it, TextStyles.Description, Colors.Description, lines = 2, modifier = Modifier.width(380.dp)) }

        Buttons(items.play(featured.play), { play(featured.play) }, { open(about) })
    }
}

/** Coming up from the cards, the one used last has the focus. Otherwise it would be the one nearest to the middle of the row */
@Composable
private fun Buttons(playText: String, play: () -> Unit, open: () -> Unit) {
    val parts = rememberParts()

    with(parts) {
        Row(Modifier.padding(top = 6.dp).parts(), Arrangement.spacedBy(10.dp)) {
            PrimaryButton(playText, play, R.drawable.ic_play, Modifier.part(0))
            GlassButton(stringResource(R.string.home_more_info), open, R.drawable.ic_info, modifier = Modifier.part(1))
        }
    }
}
