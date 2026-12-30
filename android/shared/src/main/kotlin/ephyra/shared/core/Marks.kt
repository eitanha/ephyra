package ephyra.shared.core

import ephyra.core.CoreException
import ephyra.core.CoreMarksInterface
import ephyra.core.ItemId
import ephyra.core.Mark
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the user of the open account says about items. The [Library] shows it once the server has it */
class Marks(private val core: CoreMarksInterface, private val dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    @Throws(CoreException::class)
    suspend fun set(itemId: ItemId, mark: Mark) = withContext(dispatcher) { core.set(itemId, mark) }
}
