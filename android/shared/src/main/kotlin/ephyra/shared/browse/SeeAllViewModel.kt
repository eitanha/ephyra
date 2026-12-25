package ephyra.shared.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Filter
import ephyra.core.Item
import ephyra.shared.core.Library
import ephyra.shared.core.Retry

/** All of what one row of Home shows the start of. [load] loads the pictures of its first screen */
class SeeAllViewModel(library: Library, filter: Filter, retry: Retry, load: suspend (List<Item>) -> Unit) : ViewModel() {
    val list = GrowingList(library, filter, viewModelScope, retry, load)
}
