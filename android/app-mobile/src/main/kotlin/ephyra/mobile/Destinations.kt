package ephyra.mobile

import ephyra.shared.features.Destination
import kotlinx.serialization.Serializable

/** Looking for a movie or a series by its name. The TV app has no such page yet */
@Serializable
data object Search : Destination

/** Of the app, and the way to another user. The TV app has none yet */
@Serializable
data object Settings : Destination
