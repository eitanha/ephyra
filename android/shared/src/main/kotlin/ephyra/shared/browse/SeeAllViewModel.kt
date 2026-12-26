package ephyra.shared.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Sort
import ephyra.shared.core.Library
import ephyra.shared.core.Retry
import ephyra.shared.images.InitialImages

/** All of what one row of Home shows the start of. [firstScreen] is what its loading screen waits for */
class SeeAllViewModel(library: Library, filter: Filter, retry: Retry, firstScreen: (List<Item>, Sort) -> InitialImages) : ViewModel() {
    val list = GrowingList(library, filter, viewModelScope, retry) { firstScreen(it, filter.sort) }
}
