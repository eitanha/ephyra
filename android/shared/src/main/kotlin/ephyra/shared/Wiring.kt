package ephyra.shared

import android.content.Context
import coil3.network.okhttp.asNetworkClient
import ephyra.core.Client
import ephyra.shared.core.Accounts
import ephyra.shared.core.Certificates
import ephyra.shared.core.Log
import ephyra.shared.core.Servers
import ephyra.shared.pictures.pictureLoader
import ephyra.shared.storage.TokenStore
import ephyra.shared.storage.keystoreKey
import ephyra.shared.storage.thisDevice
import okhttp3.OkHttpClient

/** Creates what both apps use, and connects it. The only place that names concrete types */
class Wiring(context: Context, development: Boolean) {
    private val folder = context.noBackupFilesDir
    private val http by lazy(::OkHttpClient)

    init {
        Log.start(folder, development)
        Certificates.useAndroid(context)
    }

    val client = Client(
        secrets = TokenStore(
            folder.resolve("tokens"),
            key = { keystoreKey("tokens") },
            unreadable = { Log.warn("tokens", "the file cannot be read: $it") },
        ),
        folder = folder.path,
        device = thisDevice(context),
    )
    val servers = Servers(client.servers())
    val accounts = Accounts(client.accounts())
    val pictures = pictureLoader(context, client.images()) { http.asNetworkClient() }
}
