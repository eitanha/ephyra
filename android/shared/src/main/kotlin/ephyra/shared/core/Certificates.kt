package ephyra.shared.core

import android.content.Context

/** Connects the core to the certificates that Android trusts */
internal object Certificates {
    init {
        System.loadLibrary("ephyra_ffi_kotlin")
    }

    /** Called once, before the core opens its first connection */
    @JvmStatic
    external fun useAndroid(context: Context)
}
