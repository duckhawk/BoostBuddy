package ru.slartus.boostbuddy.ui.widgets

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import ru.slartus.boostbuddy.ui.common.LocalPlatformConfiguration
import ru.slartus.boostbuddy.ui.common.findActivity

/** Picture-in-picture of the video screen: Android 8+ phones, entered with a button. */
internal class PictureInPictureState(private val activity: ComponentActivity?, isSupported: Boolean) {
    var isActive by mutableStateOf(activity?.isInPip == true)
        internal set

    /** Null when not available on this device. */
    val enter: ((Player) -> Unit)? =
        if (activity != null && isSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            { player -> activity.enterPip(player) }
        } else null

    /** Read from the activity: lifecycle events come before the mode change callback. */
    fun isActiveNow(): Boolean = activity?.isInPip == true
}

@Composable
internal fun rememberPictureInPicture(player: Player): PictureInPictureState {
    val activity = LocalContext.current.findActivity() as? ComponentActivity
    val isPhone = LocalPlatformConfiguration.current.platform.isPhone
    val state = remember(activity) {
        PictureInPictureState(
            activity = activity,
            isSupported = isPhone &&
                activity?.packageManager?.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) == true
        )
    }
    if (activity == null || state.enter == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return state

    DisposableEffect(activity, player) {
        val modeListener = Consumer<PictureInPictureModeChangedInfo> { info ->
            state.isActive = info.isInPictureInPictureMode
            // Expanded: the activity is started. Closed with the cross: it is already stopped.
            val isClosed = !info.isInPictureInPictureMode &&
                !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (isClosed) player.pause()
        }
        activity.addOnPictureInPictureModeChangedListener(modeListener)

        val playerListener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (activity.isInPip && events.containsAny(
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_VIDEO_SIZE_CHANGED,
                    )
                ) activity.setPictureInPictureParams(activity.pipParams(player))
            }
        }
        player.addListener(playerListener)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (player.playWhenReady) player.pausePlayer() else player.startPlayer()
            }
        }
        ContextCompat.registerReceiver(
            activity, receiver, IntentFilter(ACTION_TOGGLE), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            activity.removeOnPictureInPictureModeChangedListener(modeListener)
            player.removeListener(playerListener)
            activity.unregisterReceiver(receiver)
        }
    }
    return state
}

private const val ACTION_TOGGLE = "ru.slartus.boostbuddy.PIP_TOGGLE"

private val Activity.isInPip: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode

@RequiresApi(Build.VERSION_CODES.O)
private fun Activity.pipParams(player: Player): PictureInPictureParams {
    val isPlaying = player.playWhenReady
    val title = if (isPlaying) "Пауза" else "Продолжить"
    val toggle = RemoteAction(
        Icon.createWithResource(
            this,
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        ),
        title,
        title,
        PendingIntent.getBroadcast(
            this, 0, Intent(ACTION_TOGGLE).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE
        )
    )
    return PictureInPictureParams.Builder()
        .setAspectRatio(pipAspectRatio(player.videoSize.width, player.videoSize.height))
        .setActions(listOf(toggle))
        .build()
}

@RequiresApi(Build.VERSION_CODES.O)
private fun Activity.enterPip(player: Player) {
    // Throws when the user has forbidden it for the app in the system settings.
    runCatching { enterPictureInPictureMode(pipParams(player)) }
}

/** The system rejects ratios outside of 1:2.39 … 2.39:1. */
private fun pipAspectRatio(width: Int, height: Int): Rational = when {
    width <= 0 || height <= 0 -> Rational(16, 9)
    width > height * 2.39 -> Rational(239, 100)
    height > width * 2.39 -> Rational(100, 239)
    else -> Rational(width, height)
}
