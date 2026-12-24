package ephyra.shared.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.shared.core.Retry
import ephyra.shared.core.asUiState

/** What Home shows */
class HomeViewModel(source: HomeSource, private val retry: Retry) : ViewModel() {
    val home = source.home().asUiState(viewModelScope, retry.pressed)

    fun tryAgain() = retry.press()
}
