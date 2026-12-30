package ephyra.shared.ui.format

import java.text.Bidi
import org.junit.Assert.assertEquals
import org.junit.Test

class JoinPartsTest {

    @Test
    fun `a number after a Hebrew part stays where it is`() {
        assertEquals("2010 · IL-רתומ · 2 h 29 min", drawn(joinParts("2010", "IL-מותר", "2 h 29 min")))
        assertEquals("תיב · 192.168.1.5:8096", drawn(joinParts("בית", "192.168.1.5:8096")))
    }

    @Test
    fun `a list keeps its order`() {
        assertEquals("המרד, 2B, תשק", drawn(listOf("דרמה", "2B", "קשת").joinList()))
    }

    @Test
    fun `a line can be a part of another one`() {
        val genres = listOf("דרמה", "קומדיה").joinList()

        assertEquals("2010 · המרד, הידמוק · 8", drawn(joinParts("2010", genres, "8")))
        assertEquals("תיב · 2 · 8", drawn(joinParts(joinParts("בית", "2"), "8")))
    }

    @Test
    fun `a line without Hebrew or Arabic has no marks`() {
        assertEquals("2010 · PG-13 · Crime, Comédie", joinParts("2010", null, "", "PG-13", listOf("Crime", "Comédie").joinList()))
        assertEquals("", joinParts(null, emptyList<String>().joinList()))
    }

    /** The line as Android draws it, letter by letter from left to right. The app goes from left to right too */
    private fun drawn(line: String): String {
        val order = Bidi(line, Bidi.DIRECTION_LEFT_TO_RIGHT)
        val letters = Array<Any>(line.length) { line[it] }
        Bidi.reorderVisually(ByteArray(line.length) { order.getLevelAt(it).toByte() }, 0, letters, 0, letters.size)
        return letters.joinToString("").filterNot { it in "\u2068\u2069" }
    }
}
