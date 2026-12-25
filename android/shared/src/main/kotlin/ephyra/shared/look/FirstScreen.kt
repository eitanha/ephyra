package ephyra.shared.look

import coil3.request.ImageRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/** The [pictures] that a page waits for when it opens */
class FirstScreen(val pictures: List<ImageRequest> = emptyList())

/**
 * Loads each picture once, however often a newer page still has it. It is done when all of the newest page's are there or could not be
 * loaded
 */
suspend fun Flow<FirstScreen>.load() = loadEach { it.load() }

@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun Flow<FirstScreen>.loadEach(load: suspend (ImageRequest) -> Unit) = coroutineScope {
    val loading = mutableMapOf<ImageRequest, Job>()

    mapLatest { screen ->
        screen.pictures.map { loading.getOrPut(it) { launch { load(it) } } }.joinAll()
    }.firstOrNull()
    coroutineContext.cancelChildren() // Those that only an older page had
}
