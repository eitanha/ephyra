package ephyra.shared.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ephyra.core.Account
import ephyra.core.CoreException
import ephyra.shared.core.Accounts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [place] is where the user is in the list of users */
data class ManageState(
    val account: Account? = null,
    val place: Int = 0,
    val problem: CoreException? = null,
    val signedOut: Boolean = false,
)

/** One user on this device, who can be signed out */
class ManageViewModel(private val accounts: Accounts, private val id: String) : ViewModel() {
    private val current = MutableStateFlow(ManageState())
    val state: StateFlow<ManageState> = current.asStateFlow()

    init {
        attempt {
            val everyone = accounts.remembered()
            val place = everyone.indexOfFirst { it.id == id }
            current.value = ManageState(everyone.getOrNull(place), place, signedOut = place < 0)
        }
    }

    fun signOut() = attempt {
        accounts.signOut(id)
        current.update { it.copy(signedOut = true) }
    }

    private fun attempt(work: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                work()
            } catch (problem: CoreException) {
                current.update { it.copy(problem = problem) }
            }
        }
    }
}
