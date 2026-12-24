package ephyra.shared.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.shared.core.asUiState
import kotlinx.coroutines.flow.MutableSharedFlow

/** What Home shows */
class HomeViewModel(source: HomeSource) : ViewModel() {
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val home = source.home().asUiState(viewModelScope, again)

    fun tryAgain() {
        again.tryEmit(Unit)
    }
}
