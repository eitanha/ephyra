package ephyra.shared

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import coil3.PlatformContext
import coil3.SingletonImageLoader

/** Holds what lives as long as the process */
class EphyraApplication : Application(), SingletonImageLoader.Factory {
    val appContainer by lazy { AppContainer(this, isDevelopment) }

    override fun onCreate() {
        super.onCreate()
        appContainer // Before the first screen, so that a crash there is logged too
    }

    override fun newImageLoader(context: PlatformContext) = appContainer.imageLoader

    private val isDevelopment get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
}

val Context.appContainer get() = (applicationContext as EphyraApplication).appContainer
