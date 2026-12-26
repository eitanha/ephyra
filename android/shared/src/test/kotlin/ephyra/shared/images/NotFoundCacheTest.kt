package ephyra.shared.images

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Assert.assertEquals
import org.junit.Test

class NotFoundCacheTest {
    private val time = TestTimeSource()
    private val missing = NotFoundCache(time)

    @Test
    fun `what is missing may be there after a minute`() {
        missing += "logo"
        assertEquals(true to false, ("logo" in missing) to ("poster" in missing))

        time += 59.seconds
        assertEquals(true, "logo" in missing)

        time += 1.seconds
        assertEquals(false, "logo" in missing)
    }
}
