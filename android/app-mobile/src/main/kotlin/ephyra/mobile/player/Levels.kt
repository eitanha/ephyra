package ephyra.mobile.player

import android.app.Activity
import android.media.AudioManager
import android.provider.Settings
import kotlin.math.roundToInt

/** What a finger moves up and down at a side of the film. Its [part] is from 0 to 1 */
interface Level {
    var part: Float
}

/** Of this app only. Until it is set, it is what the user has chosen for the whole phone */
class Brightness(private val activity: Activity) : Level {
    override var part: Float
        get() = activity.window.attributes.screenBrightness.takeIf { it >= 0 } ?: ofThePhone()
        set(value) {
            activity.window.attributes = activity.window.attributes.apply { screenBrightness = value.coerceAtLeast(DARKEST) }
        }

    private fun ofThePhone() = Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, HALF) / BRIGHTEST

    private companion object {
        const val BRIGHTEST = 255f
        const val HALF = 128
        const val DARKEST = .01f
    }
}

/** Of everything that plays on the phone, as with its buttons */
class Volume(private val audio: AudioManager) : Level {
    private val loudest = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    override var part: Float
        get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / loudest
        set(value) = audio.setStreamVolume(AudioManager.STREAM_MUSIC, (value * loudest).roundToInt(), 0)
}
