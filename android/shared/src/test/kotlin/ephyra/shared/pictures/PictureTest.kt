package ephyra.shared.pictures

import ephyra.core.Image
import ephyra.core.ImageKind
import org.junit.Assert.assertEquals
import org.junit.Test

class PictureTest {
    @Test
    fun `a saved picture is found again after a restart`() {
        assertEquals("server/movie/poster/tag/200", key(ImageKind.Poster))
        assertEquals("server/movie/backdrop/tag/200", key(ImageKind.Backdrop))
        assertEquals("server/movie/logo/tag/200", key(ImageKind.Logo))
        assertEquals("server/movie/chapter-3/tag/200", key(ImageKind.Chapter(3u)))
        assertEquals("server/movie/user/tag/200", key(ImageKind.User))
    }

    private fun key(kind: ImageKind) = Picture(Image("server", "movie", kind, "tag"), 200).key
}
