package ephyra.shared.storage

import android.os.Build
import android.security.KeyStoreException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties.BLOCK_MODE_GCM
import android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE
import android.security.keystore.KeyProperties.KEY_ALGORITHM_AES
import android.security.keystore.KeyProperties.PURPOSE_DECRYPT
import android.security.keystore.KeyProperties.PURPOSE_ENCRYPT
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val KEYSTORE = "AndroidKeyStore"

/** The key with this [name] in the Android Keystore, which never lets the key itself out. It is asked for once, since that is slow */
class KeystoreKey(private val name: String) : TokenKey {
    private var known: SecretKey? = null

    override fun get(): SecretKey = known ?: (stored() ?: new()).also { known = it }

    /** The Keystore also fails when it is busy. Only Android 13 and newer say more about it than that the key is gone */
    override fun isLost(problem: GeneralSecurityException): Boolean {
        val causes = generateSequence<Throwable>(problem) { it.cause }
        return causes.any { it is KeyPermanentlyInvalidatedException || saysLost(it) }
    }

    override fun renew() {
        known = new()
    }

    private fun stored() = KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(name, null) as SecretKey?

    /** Takes the place of an old one with this name */
    private fun new(): SecretKey {
        val use = KeyGenParameterSpec.Builder(name, PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
            .setBlockModes(BLOCK_MODE_GCM)
            .setEncryptionPaddings(ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KEY_ALGORITHM_AES, KEYSTORE).apply { init(use) }.generateKey()
    }

    private fun saysLost(cause: Throwable): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || cause !is KeyStoreException) return false
        return cause.numericErrorCode == KeyStoreException.ERROR_KEY_CORRUPTED ||
            cause.numericErrorCode == KeyStoreException.ERROR_KEY_DOES_NOT_EXIST
    }
}
