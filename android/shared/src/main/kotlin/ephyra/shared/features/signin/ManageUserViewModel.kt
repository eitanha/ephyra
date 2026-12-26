package ephyra.shared.features.signin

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

/** [index] is where the user is in the list of users */
data class ManageUserState(
    val account: Account? = null,
    val index: Int = 0,
    val error: CoreException? = null,
    val isSignedOut: Boolean = false,
)

/** One user on this device, who can be signed out */
class ManageUserViewModel(private val accounts: Accounts, private val accountId: String) : ViewModel() {
    private val mutableState = MutableStateFlow(ManageUserState())
    val state: StateFlow<ManageUserState> = mutableState.asStateFlow()

    init {
        launchCatching {
            val saved = accounts.saved()
            val index = saved.indexOfFirst { it.id == accountId }
            mutableState.value = ManageUserState(saved.getOrNull(index), index, isSignedOut = index < 0)
        }
    }

    fun signOut() = launchCatching {
        accounts.signOut(accountId)
        mutableState.update { it.copy(isSignedOut = true) }
    }

    private fun launchCatching(work: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                work()
            } catch (error: CoreException) {
                mutableState.update { it.copy(error = error) }
            }
        }
    }
}
