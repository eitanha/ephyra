package ephyra.shared.storage

import ephyra.core.CoreException
import java.io.File
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EncryptedTokenStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private var key = Key()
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

        key = Key()
        assertNull(store().get("home/alice"))
        assertEquals(1, unreadable)
        store().put("home/alice", "secret-2")
        assertEquals("secret-2", store().get("home/alice"))

        file.writeBytes(byteArrayOf(1, 2, 3))
        assertNull(store().get("home/alice"))
    }

    @Test
    fun `a lost key is made anew, so users can sign in again`() {
        store().put("home/alice", "secret-1")

        key.problem = KeyLost()
        assertNull(store().get("home/alice"))
        store().put("home/alice", "secret-2")
        assertEquals("secret-2", store().get("home/alice"))
    }

    @Test
    fun `a problem that passes loses nobody's token`() {
        store().put("home/alice", "secret-1")

        key.problem = GeneralSecurityException("busy")
        assertThrows(CoreException::class.java) { store().put("home/bob", "secret-2") }
        assertThrows(CoreException::class.java) { store().get("home/alice") }

        key.problem = null
        assertEquals("secret-1", store().get("home/alice"))
    }

    private fun store() = EncryptedTokenStore(file, key, { unreadable++ })

    private class KeyLost : GeneralSecurityException()

    private class Key : EncryptionKey {
        private var key = new()
        var problem: GeneralSecurityException? = null

        override fun get() = problem?.let { throw it } ?: key
        override fun isLost(error: GeneralSecurityException) = problem is KeyLost

        override fun regenerate() {
            problem = null
            key = new()
        }

        private fun new(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}
