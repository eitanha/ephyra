package ephyra.shared.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.shared.core.Session
import ephyra.shared.core.asUiState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

/** Who is signed in, until Home has its rows */
class HomeViewModel(session: Session) : ViewModel() {
    private val again = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val account = flow { emit(session.account()) }.asUiState(viewModelScope, again)

    fun tryAgain() {
        again.tryEmit(Unit)
    }
}
