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
import ephyra.shared.images.ImageLocation
import ephyra.shared.images.PreviewSheetImage
import ephyra.shared.images.createImageLoader
import ephyra.shared.images.downloadSheet
import ephyra.shared.images.loadSheet
import ephyra.shared.playback.CapabilityProbe
import ephyra.shared.playback.ExoPlayerBackend
import ephyra.shared.playback.PlayerLog
import ephyra.shared.playback.VideoPlayer
import ephyra.shared.playback.subtitles.AssSubtitles
import ephyra.shared.storage.EncryptedTokenStore
import ephyra.shared.storage.KeystoreKey
import ephyra.shared.storage.SettingsStore
import ephyra.shared.storage.deviceInfo
import okhttp3.OkHttpClient

/** Creates what both apps use, and connects it. The only place that names concrete types */
@OptIn(UnstableApi::class)
class AppContainer(private val context: Context, isDevelopment: Boolean) {
    private val folder = context.noBackupFilesDir
    private val httpClient by lazy(::OkHttpClient)

    init {
        Log.start(folder, isDevelopment)
        Certificates.useAndroid(context)
        androidx.media3.common.util.Log.setLogger(PlayerLog)
    }

    val client = Client(
        secrets = EncryptedTokenStore(
            folder.resolve("tokens"),
            key = KeystoreKey("tokens"),
            onUnreadable = { Log.warn("tokens", "the file cannot be read: $it") },
        ),
        folder = folder.path,
        device = context.deviceInfo(),
    )
    val servers = Servers(client.servers())
    val accounts = Accounts(client.accounts())
    val settingsStore by lazy {
        SettingsStore(
            PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) { context.preferencesDataStoreFile("settings") },
        )
    }
    val imageLoader = createImageLoader(context, client.images()) { httpClient.asNetworkClient() }
    private val capabilityProbe = CapabilityProbe(context)

    /** The pictures over the bar while the user seeks, drawn [width] pixels wide */
    fun seekPreviewLoader(session: Session, width: Int): SeekPreviewLoader {
        fun sheet(previews: VideoPreviews, index: Int) = PreviewSheetImage(previews, index) {
            session.previewSheet(previews, index).let { ImageLocation(it.url, it.headers) }
        }

        return SeekPreviewLoader(
            width,
            downloadSheet = { previews, index -> imageLoader.downloadSheet(context, sheet(previews, index)) },
            loadSheet = { previews, index -> imageLoader.loadSheet(context, sheet(previews, index)) },
        )
    }

    /** A new one for each time something plays, so none keeps a decoder while nothing does */
    fun createVideoPlayer(): VideoPlayer {
        val assSubtitles = AssSubtitles(context)
        return ExoPlayerBackend(ExoPlayerBackend.createPlayer(context, assSubtitles), httpClient, capabilityProbe, assSubtitles)
    }
}
