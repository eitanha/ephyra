package ephyra.shared

import android.content.Context
import ephyra.core.Client
import ephyra.shared.core.Certificates
import ephyra.shared.core.Log
import ephyra.shared.core.Servers

/** Creates what both apps use, and connects it. The only place that names concrete types */
class Wiring(context: Context, development: Boolean) {
    init {
        Log.start(folder = context.noBackupFilesDir, development)
        Certificates.useAndroid(context)
    }

    private val client = Client()

    val servers = Servers(client.servers())
}
