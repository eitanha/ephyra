package ephyra.shared.signin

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
    data object Off : QuickConnectState
    data class Waiting(val code: String, val left: Duration) : QuickConnectState

    /** Tried again by itself, a little later */
    data class Failed(val problem: CoreException) : QuickConnectState
    data class Approved(val account: Account) : QuickConnectState
}

/** Shows a code until the user approves it, and a new one each time it gets too old */
fun quickConnect(accounts: Accounts, server: String): Flow<QuickConnectState> = flow {
    if (!accounts.options(server).quickConnect) return@flow emit(QuickConnectState.Off)

    do {
        val approved = showUntilItEnds(accounts.quickConnect(server))
    } while (!approved)
}.retryWhen { problem, _ ->
    if (problem !is CoreException) return@retryWhen false
    emit(QuickConnectState.Failed(problem))
    delay(5.seconds)
    true
}

private suspend fun FlowCollector<QuickConnectState>.showUntilItEnds(code: QuickConnectCode): Boolean {
    var approved = false

    emitAll(
        merge(countdown(code), approval(code)).transformWhile {
            if (it != null) emit(it)
            approved = it is QuickConnectState.Approved
            it is QuickConnectState.Waiting
        },
    )
    return approved
}

private fun countdown(code: QuickConnectCode) = flow {
    var left = code.lasts

    while (left > Duration.ZERO) {
        emit(QuickConnectState.Waiting(code.code, left))
        delay(1.seconds)
        left -= 1.seconds
    }
    emit(null)
}

/** Null when the code is too old */
private fun approval(code: QuickConnectCode) = flow {
    val account = code.approved()
    if (account == null) delay(1.seconds) // So a server that forgets every code is not asked without a pause
    emit(account?.let(QuickConnectState::Approved))
}
