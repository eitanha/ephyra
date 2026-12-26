package ephyra.shared.images

import ephyra.core.Image
import org.junit.Assert.assertEquals
import org.junit.Test

class SizedImageTest {
    @Test
    fun `a saved picture is found again after a restart`() {
        val poster = Image(serverId = "home", id = "Items/movie/Images/Primary?tag=3f")

        assertEquals("home/Items/movie/Images/Primary?tag=3f/200", SizedImage(poster, 200).key)
    }

    @Test
    fun `one that is not retried is the same saved picture`() {
        val logo = Image(serverId = "home", id = "Items/movie/Images/Logo?tag=3f")

        assertEquals(SizedImage(logo, 200).key, SizedImage(logo, 200, shouldRetry = false).key)
    }
}
