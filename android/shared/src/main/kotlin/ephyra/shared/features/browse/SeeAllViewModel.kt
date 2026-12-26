package ephyra.shared.features.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.core.Sort
import ephyra.shared.core.Library
import ephyra.shared.features.PaginatedItems
import ephyra.shared.features.Retry
import ephyra.shared.images.InitialImages

/** All of what one row of Home shows the start of. [initialImages] is what its loading screen waits for */
class SeeAllViewModel(library: Library, filter: Filter, retry: Retry, initialImages: (List<Item>, Sort) -> InitialImages) : ViewModel() {
    val items = PaginatedItems(library, filter, viewModelScope, retry) { initialImages(it, filter.sort) }
}
