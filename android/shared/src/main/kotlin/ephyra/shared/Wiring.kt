package ephyra.shared

import android.content.Context
import androidx.annotation.OptIn
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.media3.common.util.UnstableApi
import coil3.network.okhttp.asNetworkClient
import ephyra.core.Client
import ephyra.core.VideoPreviews
import ephyra.shared.core.Accounts
import ephyra.shared.core.Certificates
import ephyra.shared.core.Log
import ephyra.shared.core.Servers
import ephyra.shared.core.Session
import ephyra.shared.pictures.SheetPicture
import ephyra.shared.pictures.download
import ephyra.shared.pictures.pictureLoader
import ephyra.shared.pictures.sheet
import ephyra.shared.player.CapabilityProbe
import ephyra.shared.player.ExoPlayerBackend
import ephyra.shared.player.PlayerLog
import ephyra.shared.player.SeekPreviews
import ephyra.shared.player.StyledSubtitles
import ephyra.shared.player.VideoPlayer
import ephyra.shared.settings.SettingsStore
import ephyra.shared.storage.KeystoreKey
import ephyra.shared.storage.TokenStore
import ephyra.shared.storage.thisDevice
import okhttp3.OkHttpClient

/** Creates what both apps use, and connects it. The only place that names concrete types */
@OptIn(UnstableApi::class)
class Wiring(private val context: Context, development: Boolean) {
    private val folder = context.noBackupFilesDir
    private val http by lazy(::OkHttpClient)

    init {
        Log.start(folder, development)
        Certificates.useAndroid(context)
        androidx.media3.common.util.Log.setLogger(PlayerLog)
    }

    val client = Client(
        secrets = TokenStore(
            folder.resolve("tokens"),
            key = KeystoreKey("tokens"),
            unreadable = { Log.warn("tokens", "the file cannot be read: $it") },
        ),
        folder = folder.path,
        device = thisDevice(context),
    )
    val servers = Servers(client.servers())
    val accounts = Accounts(client.accounts())
    val settings by lazy {
        SettingsStore(
            PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) { context.preferencesDataStoreFile("settings") },
        )
    }
    val pictures = pictureLoader(context, client.images()) { http.asNetworkClient() }
    private val probe = CapabilityProbe(context)

    /** The pictures over the bar while the user seeks, drawn [width] pixels wide */
    fun seekPreviews(session: Session, width: Int): SeekPreviews {
        fun sheet(of: VideoPreviews, number: Int) = SheetPicture(of, number) { session.sheet(of, number) }

        return SeekPreviews(
            width,
            download = { of, number -> pictures.download(context, sheet(of, number)) },
            load = { of, number -> pictures.sheet(context, sheet(of, number)) },
        )
    }

    /** A new one for each time something plays, so none keeps a decoder while nothing does */
    fun videoPlayer(): VideoPlayer {
        val styled = StyledSubtitles(context)
        return ExoPlayerBackend(ExoPlayerBackend.player(context, styled), http, probe, styled)
    }
}
