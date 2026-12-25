package ephyra.shared.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.shared.core.Retry
import ephyra.shared.core.keepLast
import ephyra.shared.core.orError
import ephyra.shared.core.waitFor

/** What Home shows. [load] loads the pictures of its first screen */
class HomeViewModel(source: HomeSource, private val retry: Retry, load: suspend (Home) -> Unit) : ViewModel() {
    val home = source.home().orError().waitFor(load).keepLast(viewModelScope, retry.pressed)

    fun tryAgain() = retry.press()
}
