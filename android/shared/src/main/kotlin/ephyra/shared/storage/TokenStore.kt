package ephyra.shared.storage

import ephyra.core.CoreException
import ephyra.core.SecretStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.GeneralSecurityException
import java.util.Properties
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** What the tokens are encrypted with */
interface TokenKey {
    fun get(): SecretKey

    /** Whether it can never be used again. Any other [problem] can pass */
    fun isLost(problem: GeneralSecurityException): Boolean

    /** Makes a new one. What the old one encrypted cannot be read any more */
    fun renew()
}

/**
 * Keeps the access tokens in one encrypted file.
 *
 * When that can never be read again, it counts as empty, so the users sign in again. [unreadable] hears why. Any other problem
 * fails the call before it writes, so the tokens are still there the next time.
 */
class TokenStore(
    private val file: File,
    private val key: TokenKey,
    private val unreadable: (GeneralSecurityException) -> Unit,
) : SecretStore {
    @Synchronized
    override fun get(key: String): String? = read().getProperty(key)

    @Synchronized
    override fun put(key: String, value: String) = write(read().apply { setProperty(key, value) })

    @Synchronized
    override fun delete(key: String) = write(read().apply { remove(key) })

    private fun read(): Properties {
        val tokens = Properties()
        if (file.exists()) tokens.load(content().inputStream())
        return tokens
    }

    private fun content(): ByteArray = try {
        decrypt(file.readBytes())
    } catch (problem: GeneralSecurityException) {
        when {
            key.isLost(problem) -> key.renew()
            problem !is AEADBadTagException -> throw CoreException.Internal("the tokens cannot be read now: $problem")
        }
        unreadable(problem)
        ByteArray(0)
    }

    /** All or nothing, also when the TV loses its power halfway */
    private fun write(tokens: Properties) {
        val new = File(file.path + ".new")
        val text = ByteArrayOutputStream().also { tokens.store(it, null) }

        FileOutputStream(new).use {
            it.write(encrypt(text.toByteArray()))
            it.fd.sync()
        }
        Files.move(new.toPath(), file.toPath(), ATOMIC_MOVE)
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key.get()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun decrypt(bytes: ByteArray): ByteArray {
        if (bytes.size < IV_SIZE) throw AEADBadTagException("the file was cut off")

        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, key.get(), GCMParameterSpec(TAG_SIZE, bytes, 0, IV_SIZE))
        return cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE)
    }

    private companion object {
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV_SIZE = 12

        /** In bits, as Android counts it */
        const val TAG_SIZE = 128
    }
}
