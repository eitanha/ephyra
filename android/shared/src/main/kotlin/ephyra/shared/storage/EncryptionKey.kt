package ephyra.shared.storage

import java.security.GeneralSecurityException
import javax.crypto.SecretKey

/** What the tokens are encrypted with */
interface EncryptionKey {
    fun get(): SecretKey

    /** Whether it can never be used again. Any other [error] can pass */
    fun isLost(error: GeneralSecurityException): Boolean

    /** Makes a new one. What the old one encrypted cannot be read any more */
    fun regenerate()
}
