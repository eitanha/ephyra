package ephyra.shared.storage

import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TokenStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val key = newKey()
    private var unreadable = 0
    private val file get() = File(folder.root, "tokens")

    @Test
    fun `keeps the tokens after a restart`() {
        store().apply {
            put("home/alice", "secret-1")
            put("home/bob", "secret-2")
            put("home/alice", "secret-3")
            delete("home/bob")
        }

        val later = store()
        assertEquals("secret-3", later.get("home/alice"))
        assertNull(later.get("home/bob"))
    }

    @Test
    fun `nobody can read the file`() {
        store().put("home/alice", "secret-1")

        val written = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("secret-1" in written || "alice" in written)
    }

    @Test
    fun `starts empty when the key is gone or the file is broken`() {
        store().put("home/alice", "secret-1")

        val other = store(newKey())
        assertNull(other.get("home/alice"))
        assertEquals(1, unreadable)
        other.put("home/alice", "secret-2")
        assertEquals("secret-2", other.get("home/alice"))

        file.writeBytes(byteArrayOf(1, 2, 3))
        assertNull(other.get("home/alice"))
    }

    private fun store(key: SecretKey = this.key) = TokenStore(file, { key }, { unreadable++ })

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
}
