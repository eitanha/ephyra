package ephyra.shared.storage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.BLOCK_MODE_GCM
import android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE
import android.security.keystore.KeyProperties.KEY_ALGORITHM_AES
import android.security.keystore.KeyProperties.PURPOSE_DECRYPT
import android.security.keystore.KeyProperties.PURPOSE_ENCRYPT
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val KEYSTORE = "AndroidKeyStore"

/** The key with this name in the Android Keystore, which never lets the key itself out. Made the first time */
fun keystoreKey(name: String): SecretKey {
    val keys = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    keys.getKey(name, null)?.let { return it as SecretKey }

    val use = KeyGenParameterSpec.Builder(name, PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
        .setBlockModes(BLOCK_MODE_GCM)
        .setEncryptionPaddings(ENCRYPTION_PADDING_NONE)
        .build()
    return KeyGenerator.getInstance(KEY_ALGORITHM_AES, KEYSTORE).apply { init(use) }.generateKey()
}
