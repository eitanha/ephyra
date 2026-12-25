package ephyra.mobile.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import ephyra.mobile.R
import ephyra.shared.R as Shared

/** What the small window can do. Android draws its buttons, and tells the app when one is pressed */
private enum class WindowButton(@DrawableRes val icon: Int) {
    Back(R.drawable.ic_skip_back),
    Play(Shared.drawable.ic_player_play),
    Pause(Shared.drawable.ic_player_pause),
    Forward(R.drawable.ic_skip_forward);

    val action = "ephyra.mobile.player.$name"
}

/** While the film [plays], leaving the app puts it in a small window over the other apps. With the buttons for that window */
@Composable
fun SmallWindow(player: Player, plays: Boolean, skipSeconds: Int) {
    val activity = LocalActivity.current ?: return

    LaunchedEffect(activity, plays, skipSeconds) {
        val buttons = listOf(WindowButton.Back, if (plays) WindowButton.Pause else WindowButton.Play, WindowButton.Forward)
        val window = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setAutoEnterEnabled(plays)
            .setActions(buttons.map { activity.remote(it, skipSeconds) })
        activity.setPictureInPictureParams(window.build())
    }
    DisposableEffect(activity, player, skipSeconds) {
        val pressed = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                WindowButton.entries.find { it.action == intent.action }?.let { player.press(it, skipSeconds) }
            }
        }
        val filter = IntentFilter().apply { WindowButton.entries.forEach { addAction(it.action) } }
        ContextCompat.registerReceiver(activity, pressed, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { activity.unregisterReceiver(pressed) }
    }
}

private fun Player.press(button: WindowButton, skipSeconds: Int) = when (button) {
    WindowButton.Back -> seekTo((currentPosition - skipSeconds * 1_000L).coerceAtLeast(0))
    WindowButton.Play -> play()
    WindowButton.Pause -> pause()
    WindowButton.Forward -> seekTo(currentPosition + skipSeconds * 1_000L)
}

private fun Context.remote(button: WindowButton, skipSeconds: Int): RemoteAction {
    val says = when (button) {
        WindowButton.Back -> resources.getQuantityString(R.plurals.player_back, skipSeconds, skipSeconds)
        WindowButton.Play -> getString(Shared.string.play)
        WindowButton.Pause -> getString(Shared.string.player_pause)
        WindowButton.Forward -> resources.getQuantityString(R.plurals.player_forward, skipSeconds, skipSeconds)
    }
    val press = Intent(button.action).setPackage(packageName)
    return RemoteAction(Icon.createWithResource(this, button.icon), says, says, PendingIntent.getBroadcast(this, 0, press, PendingIntent.FLAG_IMMUTABLE))
}
