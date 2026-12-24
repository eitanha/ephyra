package ephyra.shared.storage

import ephyra.core.SecretStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.GeneralSecurityException
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the access tokens in one encrypted file. [key] is asked for once, since the Keystore is slow.
 *
 * A file that cannot be read any more counts as empty, so the users sign in again. [unreadable] hears why.
 */
class TokenStore(
    private val file: File,
    key: () -> SecretKey,
    private val unreadable: (GeneralSecurityException) -> Unit,
) : SecretStore {
    private val key by lazy(key)

    @Synchronized
    override fun get(key: String): String? = read().getProperty(key)

    @Synchronized
    override fun put(key: String, value: String) = write(read().apply { setProperty(key, value) })

    @Synchronized
    override fun delete(key: String) = write(read().apply { remove(key) })

    private fun read(): Properties {
        val tokens = Properties()
        if (!file.exists()) return tokens

        try {
            tokens.load(decrypt(file.readBytes()).inputStream())
        } catch (problem: GeneralSecurityException) {
            unreadable(problem)
        }
        return tokens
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
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key) }
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun decrypt(bytes: ByteArray): ByteArray {
        if (bytes.size < IV_BYTES) throw GeneralSecurityException("the file was cut off")

        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        return cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
    }

    private companion object {
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
