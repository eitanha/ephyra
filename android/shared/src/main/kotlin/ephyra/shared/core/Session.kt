package ephyra.shared.core

import ephyra.core.Account
import ephyra.core.CoreSessionInterface
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** The open account, and what belongs to it */
class Session(
    private val core: CoreSessionInterface,
    private val background: CoroutineDispatcher = Dispatchers.Default,
) {
    val library = Library(core.library(), background)

    /** The account as this device knows it, then as the server has it */
    fun account(): Flow<Account> = flow {
        emit(core.rememberedAccount())
        emit(core.account())
    }.distinctUntilChanged().flowOn(background)
}
