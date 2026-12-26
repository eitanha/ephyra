package ephyra.shared.features.signin

import ephyra.core.Account
import ephyra.core.CoreException
import ephyra.shared.core.Accounts
import ephyra.shared.core.QuickConnectCode
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.transformWhile

/** What the Quick Connect half of the sign-in page shows */
sealed interface QuickConnectState {
    data object Loading : QuickConnectState

    /** The server has it turned off */
    data object Disabled : QuickConnectState
    data class Waiting(val code: String, val remaining: Duration) : QuickConnectState

    /** Tried again by itself, a little later */
    data class Failed(val error: CoreException) : QuickConnectState
    data class Approved(val account: Account) : QuickConnectState
}

/** Shows a code until the user approves it, and a new one each time it gets too old */
fun quickConnectStates(accounts: Accounts, serverId: String): Flow<QuickConnectState> = flow {
    if (!accounts.signInOptions(serverId).quickConnect) return@flow emit(QuickConnectState.Disabled)

    do {
        val isApproved = emitUntilExpired(accounts.startQuickConnect(serverId))
    } while (!isApproved)
}.retryWhen { error, _ ->
    if (error !is CoreException) return@retryWhen false
    emit(QuickConnectState.Failed(error))
    delay(5.seconds)
    true
}

private suspend fun FlowCollector<QuickConnectState>.emitUntilExpired(code: QuickConnectCode): Boolean {
    var isApproved = false

    emitAll(
        merge(countdown(code), approval(code)).transformWhile {
            if (it != null) emit(it)
            isApproved = it is QuickConnectState.Approved
            it is QuickConnectState.Waiting
        },
    )
    return isApproved
}

private fun countdown(code: QuickConnectCode) = flow {
    var remaining = code.lifetime

    while (remaining > Duration.ZERO) {
        emit(QuickConnectState.Waiting(code.code, remaining))
        delay(1.seconds)
        remaining -= 1.seconds
    }
    emit(null)
}

/** Null when the code is too old */
private fun approval(code: QuickConnectCode) = flow {
    val account = code.waitForApproval()
    if (account == null) delay(1.seconds) // So a server that forgets every code is not asked without a pause
    emit(account?.let(QuickConnectState::Approved))
}
