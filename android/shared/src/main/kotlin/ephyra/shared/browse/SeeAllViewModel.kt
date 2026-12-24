package ephyra.shared.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Filter
import ephyra.shared.core.Library
import ephyra.shared.core.Retry

/** All of what one row of Home shows the start of */
class SeeAllViewModel(library: Library, filter: Filter, retry: Retry) : ViewModel() {
    val list = GrowingList(library, filter, viewModelScope, retry)
}
