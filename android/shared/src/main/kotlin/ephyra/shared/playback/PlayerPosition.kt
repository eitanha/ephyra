package ephyra.shared.playback

import androidx.media3.common.Player
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Where the video is */
val Player.position: Duration get() = currentPosition.coerceAtLeast(0).milliseconds

fun Player.seekTo(position: Duration) = seekTo(position.inWholeMilliseconds)
