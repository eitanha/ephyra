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
import ephyra.shared.features.details.DetailsFormatter
import ephyra.shared.features.details.initials
import ephyra.shared.ui.components.Icon
import ephyra.shared.ui.components.Label
import ephyra.shared.ui.components.RemoteImage
import ephyra.shared.ui.format.isStarted
import ephyra.shared.ui.format.progress
import ephyra.shared.ui.theme.Colors

/** A tablet has room for what it is about. On the page of an episode, that one [is the current][isCurrent] one, with a line around it */
@Composable
fun EpisodeCard(episode: Item, isCurrent: Boolean, texts: DetailsFormatter, open: () -> Unit) = WideCard(
    episode.backdrop,
    texts.episodeTitle(episode),
    texts.episodeDetail(episode, isCurrent),
    open,
    sizes().episode,
    watched = if (episode.isStarted) episode.progress() else 0f,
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
    val look = sizes().person

    Column(Modifier.width(look.picture.width), Arrangement.spacedBy(sizes().underPicture), Alignment.CenterHorizontally) {
        Box(Modifier.size(look.picture).clip(CircleShape).background(Colors.Shape), Alignment.Center) {
            Label(initials(person.name), TextStyles.Initials, Colors.Detail, maxLines = 1)
            person.image?.let { RemoteImage(it, look.picture, Modifier.fillMaxSize(), transformation = look.change) }
        }
        Column(
            Modifier.heightIn(min = heightOf(look.title, look.title, TextStyles.PersonRole)),
            Arrangement.spacedBy(2.dp),
            Alignment.CenterHorizontally,
        ) {
            Label(person.name, look.title, Colors.Text, maxLines = 2)
            Label(role, TextStyles.PersonRole, Colors.Detail, maxLines = 1)
        }
    }
}
