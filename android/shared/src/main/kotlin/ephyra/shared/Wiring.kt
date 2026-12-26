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
import ephyra.shared.features.player.SeekPreviewLoader
import ephyra.shared.pictures.SheetPicture
import ephyra.shared.pictures.download
import ephyra.shared.pictures.pictureLoader
import ephyra.shared.pictures.sheet
import ephyra.shared.playback.CapabilityProbe
import ephyra.shared.playback.ExoPlayerBackend
import ephyra.shared.playback.PlayerLog
import ephyra.shared.playback.VideoPlayer
import ephyra.shared.playback.subtitles.AssSubtitles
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
    fun seekPreviewLoader(session: Session, width: Int): SeekPreviewLoader {
        fun sheet(previews: VideoPreviews, index: Int) = SheetPicture(previews, index) { session.sheet(previews, index) }

        return SeekPreviewLoader(
            width,
            downloadSheet = { previews, index -> pictures.download(context, sheet(previews, index)) },
            loadSheet = { previews, index -> pictures.sheet(context, sheet(previews, index)) },
        )
    }

    /** A new one for each time something plays, so none keeps a decoder while nothing does */
    fun createVideoPlayer(): VideoPlayer {
        val assSubtitles = AssSubtitles(context)
        return ExoPlayerBackend(ExoPlayerBackend.createPlayer(context, assSubtitles), http, probe, assSubtitles)
    }
}
