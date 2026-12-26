package ephyra.shared.images

import android.content.ContextWrapper
import coil3.request.ImageRequest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InitialImagesTest {
    private val asked = mutableListOf<Any>()
    private val loaded = mutableListOf<Any>()

    @Test
    fun `a picture that a newer page still has goes on loading`() = runTest {
        val pages = flow { emit(screen("backdrop")); delay(300); emit(screen("backdrop", "card")) }

        assertEquals(800L, timeOf(pages))
        assertEquals(listOf("backdrop", "card"), asked)
        assertEquals(listOf("backdrop", "card"), loaded)
    }

    @Test
    fun `it does not wait for a picture that only an older page had`() = runTest {
        val pages = flow { emit(screen("slow")); delay(100); emit(screen("card")) }

        assertEquals(600L, timeOf(pages))
        assertEquals(listOf("card"), loaded)
    }

    @Test
    fun `it does not wait for a newer page once everything is loaded`() = runTest {
        assertEquals(500L, timeOf(flow { emit(screen("backdrop")); awaitCancellation() }))
        assertEquals(listOf("backdrop"), loaded)
    }

    private suspend fun TestScope.timeOf(pages: Flow<InitialImages>): Long {
        pages.loadEach {
            asked += it.data
            delay(if (it.data == "slow") 2000 else 500)
            loaded += it.data
        }
        return currentTime
    }

    /** Each has new requests, as the apps make them */
    private fun screen(vararg pictures: String) =
        InitialImages(pictures.map { ImageRequest.Builder(context).data(it).size(100, 150).build() })

    private val context = ContextWrapper(null)
}
