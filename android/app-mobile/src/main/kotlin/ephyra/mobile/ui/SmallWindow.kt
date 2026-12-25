package ephyra.mobile.ui

import android.app.AppOpsManager
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer

/** Whether the app is in Android's small window over other apps, which gets no touches */
@Composable
fun isInSmallWindow(): Boolean {
    val activity = LocalActivity.current as? ComponentActivity ?: return false
    var small by remember(activity) { mutableStateOf(activity.isInPictureInPictureMode) }

    DisposableEffect(activity) {
        val changed = Consumer<PictureInPictureModeChangedInfo> { small = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(changed)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(changed) }
    }
    return small
}

/** Goes into the small window, as it was set up last. Null when the device has none, or the user does not allow it */
@Composable
fun goToSmallWindow(): (() -> Unit)? {
    val activity = LocalActivity.current ?: return null
    val works = remember(activity) { activity.hasSmallWindow() }
    if (!works) return null
    return { activity.enterPictureInPictureMode(PictureInPictureParams.Builder().build()) }
}

private fun Context.hasSmallWindow(): Boolean {
    if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return false
    val allowed = getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, Process.myUid(), packageName)
    return allowed == AppOpsManager.MODE_ALLOWED
}
