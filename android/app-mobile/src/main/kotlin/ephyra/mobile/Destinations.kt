package ephyra.mobile

import ephyra.shared.session.Destination
import kotlinx.serialization.Serializable

/** Looking for a movie or a series by its name. The TV app has no such page yet */
@Serializable
data object Search : Destination
