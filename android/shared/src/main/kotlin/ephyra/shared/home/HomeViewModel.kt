package ephyra.shared.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.shared.core.Retry
import ephyra.shared.core.keepLast
import ephyra.shared.core.orError
import ephyra.shared.core.waitFor
import ephyra.shared.images.InitialImages
import ephyra.shared.images.load
import kotlinx.coroutines.flow.map

/** What Home shows. [firstScreen] is what its loading screen waits for */
class HomeViewModel(source: HomeSource, private val retry: Retry, firstScreen: (Home) -> InitialImages) : ViewModel() {
    val home = source.home().orError().waitFor { it.map(firstScreen).load() }.keepLast(viewModelScope, retry.pressed)

    fun tryAgain() = retry.press()
}
