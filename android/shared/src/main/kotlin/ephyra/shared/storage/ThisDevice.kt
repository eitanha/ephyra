package ephyra.shared.storage

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import ephyra.core.Device

/** How servers know this device. The id stays the same when the app is installed again */
@SuppressLint("HardwareIds") // Jellyfin keeps one sign-in for each user and device, so the id has to last
fun thisDevice(context: Context): Device {
    val settings = context.contentResolver
    val name = Settings.Global.getString(settings, Settings.Global.DEVICE_NAME)

    return Device(
        id = Settings.Secure.getString(settings, Settings.Secure.ANDROID_ID),
        name = name ?: "${Build.MANUFACTURER} ${Build.MODEL}",
    )
}
