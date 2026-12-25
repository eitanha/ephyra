package ephyra.mobile.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import ephyra.core.Item
import ephyra.core.Person
import ephyra.mobile.components.WatchedSign
import ephyra.mobile.components.WideCard
import ephyra.mobile.components.lineAroundPicture
import ephyra.mobile.ui.TextStyles
import ephyra.mobile.ui.heightOf
import ephyra.mobile.ui.isWide
import ephyra.mobile.ui.sizes
import ephyra.shared.R as Shared
import ephyra.shared.look.Colors
import ephyra.shared.look.HeadAndShoulders
import ephyra.shared.look.Icon
import ephyra.shared.look.Label
import ephyra.shared.look.Picture
import ephyra.shared.texts.DetailsTexts
import ephyra.shared.texts.initials
import ephyra.shared.texts.progress

/** A tablet has room for what it is about. On the page of an episode, that one [is the current][isCurrent] one, with a line around it */
@Composable
fun EpisodeCard(episode: Item, isCurrent: Boolean, texts: DetailsTexts, open: () -> Unit) = WideCard(
    episode.backdrop,
    texts.episodeTitle(episode),
    texts.episodeDetail(episode, isCurrent),
    open,
    sizes().largeCard,
    watched = if (episode.positionMs > 0UL) episode.progress() else 0f,
    about = if (isWide()) episode.overview.orEmpty() else null,
    modifier = if (isCurrent) Modifier.lineAroundPicture() else Modifier,
) {
    if (episode.watched) WatchedSign()
}

/** On something that plays at once */
@Composable
fun BoxScope.PlaySign() {
    Box(
        Modifier.align(Alignment.Center).size(40.dp).background(Colors.Scrim, CircleShape).border(1.dp, Colors.ScrimLine, CircleShape),
        Alignment.Center,
    ) { Icon(Shared.drawable.ic_play, Colors.Text, Modifier.size(16.dp)) }
}

/** The letters of the name are there until the picture is. Nothing opens, since people have no page yet */
@Composable
fun PersonCard(person: Person, role: String) {
    val side = sizes().person

    Column(Modifier.width(side), Arrangement.spacedBy(sizes().underPicture), Alignment.CenterHorizontally) {
        Box(Modifier.size(side).clip(CircleShape).background(Colors.Shape), Alignment.Center) {
            Label(initials(person.name), TextStyles.Initials, Colors.Detail, lines = 1)
            person.picture?.let { Picture(it, DpSize(side, side), Modifier.fillMaxSize(), change = HeadAndShoulders) }
        }
        Column(
            Modifier.heightIn(min = heightOf(TextStyles.PersonName, TextStyles.PersonName, TextStyles.PersonRole)),
            Arrangement.spacedBy(2.dp),
            Alignment.CenterHorizontally,
        ) {
            Label(person.name, TextStyles.PersonName, Colors.Text, lines = 2)
            Label(role, TextStyles.PersonRole, Colors.Detail, lines = 1)
        }
    }
}
