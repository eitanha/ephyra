package ephyra.shared.pictures

import ephyra.core.Image
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureTest {
    @Test
    fun `a saved picture is found again after a restart`() {
        val poster = Image(server = "home", id = "Items/movie/Images/Primary?tag=3f")

        assertEquals("home/Items/movie/Images/Primary?tag=3f/200", Picture(poster, 200).key)
    }
}
