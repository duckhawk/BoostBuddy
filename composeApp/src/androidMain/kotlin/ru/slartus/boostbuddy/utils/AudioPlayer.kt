package ru.slartus.boostbuddy.utils

import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.slartus.boostbuddy.playback.AudioPlaybackService
import kotlin.time.Duration.Companion.seconds

/**
 * Controls the player living in [AudioPlaybackService]. The connection is made on the first
 * [play] and dropped when the service clears its playlist (the app is swiped away).
 */
actual class AudioPlayer actual constructor(
    private val platformConfiguration: PlatformConfiguration,
    private val coroutineScope: CoroutineScope,
    private val listener: AudioPlayerStateListener
) {
    private var timerJob: Job? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var player: MediaController? = null

    /** What to do once connected; only the latest request matters. */
    private var pendingPlay: ((Player) -> Unit)? = null

    /** The latest requested speed; may change while the connection is being made. */
    private var speed = 1f

    actual fun play(track: AudioTrack, startPosition: Int, speed: Float) {
        stopTimer()
        this.speed = speed
        listener.onStateChanged(AudioPlayerState.Preparing)
        withPlayer { player ->
            // Not setMediaItem(item, position): a controller reports the old position after it
            // until the session answers, and a pause in between would save that one.
            player.setMediaItems(listOf(track.toMediaItem()), 0, startPosition * 1000L)
            player.setPlaybackSpeed(this.speed)
            player.prepare()
            player.play()
        }
    }

    actual fun pause() {
        pendingPlay = null
        stopTimer()
        val player = player ?: return
        if (!player.playWhenReady) return
        player.pause()
        listener.onStateChanged(AudioPlayerState.Paused(getCurrentPositionSeconds()))
    }

    actual fun resume() {
        val player = player ?: return
        if (player.playbackState == Player.STATE_IDLE) {
            listener.onStateChanged(AudioPlayerState.Preparing)
            player.prepare()
        }
        player.play()
    }

    actual fun release() {
        disconnect()
    }

    actual fun seekTo(position: Int) {
        val player = player ?: return
        player.seekTo(position * 1000L)
        if (player.isPlaying)
            listener.onStateChanged(AudioPlayerState.Playing(position))
        else
            listener.onStateChanged(AudioPlayerState.Paused(position))
    }

    actual fun setSpeed(speed: Float) {
        this.speed = speed
        player?.setPlaybackSpeed(speed)
    }

    private fun withPlayer(action: (Player) -> Unit) {
        player?.let { return action(it) }
        pendingPlay = action
        if (controllerFuture != null) return
        val context = platformConfiguration.androidContext
        val token = SessionToken(context, ComponentName(context, AudioPlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (controller === player) disconnect()
                }
            })
            .buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (future !== controllerFuture) return@addListener
                val controller = runCatching { future.get() }
                    .onFailure { Napier.e(tag = LOG_TAG, throwable = it) { "connection failed" } }
                    .getOrNull()
                if (controller == null) {
                    controllerFuture = null
                    pendingPlay = null
                    listener.onStateChanged(AudioPlayerState.Error)
                    return@addListener
                }
                controller.addListener(PlayerListener(controller))
                player = controller
                val pending = pendingPlay
                pendingPlay = null
                pending?.invoke(controller)
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun disconnect() {
        stopTimer()
        pendingPlay = null
        val future = controllerFuture ?: return
        controllerFuture = null
        player?.run {
            stop()
            clearMediaItems()
        }
        player = null
        MediaController.releaseFuture(future)
        listener.onStateChanged(AudioPlayerState.Stopped)
    }

    private inner class PlayerListener(private val controller: MediaController) : Player.Listener {
        private val isCurrent: Boolean get() = controller === player

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            // Posted: the controller must not be released from its own callback.
            if (isCurrent && timeline.isEmpty) coroutineScope.launch {
                if (isCurrent && controller.currentTimeline.isEmpty) disconnect()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!isCurrent) return
            when (playbackState) {
                Player.STATE_BUFFERING -> listener.onStateChanged(AudioPlayerState.Preparing)

                Player.STATE_READY ->
                    if (!controller.playWhenReady) {
                        listener.onStateChanged(AudioPlayerState.Paused(getCurrentPositionSeconds()))
                    }

                Player.STATE_ENDED -> {
                    stopTimer()
                    listener.onStateChanged(AudioPlayerState.Completed)
                }

                Player.STATE_IDLE -> Unit
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // isPlaying is false while buffering, so a pause or resume from outside of the app
            // is not reported by onIsPlayingChanged then.
            if (!isCurrent || controller.playbackState != Player.STATE_BUFFERING) return
            listener.onStateChanged(
                if (playWhenReady) AudioPlayerState.Preparing
                else AudioPlayerState.Paused(getCurrentPositionSeconds())
            )
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isCurrent) return
            if (isPlaying) {
                listener.onStateChanged(AudioPlayerState.Playing(getCurrentPositionSeconds()))
                startTimer()
            } else {
                stopTimer()
                // Paused outside of the app UI: notification, headset, audio focus.
                if (controller.playbackState == Player.STATE_READY) {
                    listener.onStateChanged(AudioPlayerState.Paused(getCurrentPositionSeconds()))
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!isCurrent) return
            Napier.e(tag = LOG_TAG, throwable = error) { "playback error code=${error.errorCodeName}" }
            stopTimer()
            listener.onStateChanged(AudioPlayerState.Error)
        }
    }

    private fun startTimer() {
        stopTimer()
        timerJob = coroutineScope.launch {
            while (true) {
                player?.let {
                    if (it.isPlaying)
                        listener.onStateChanged(AudioPlayerState.Playing(getCurrentPositionSeconds()))
                }
                delay(1.seconds)
            }
        }
    }

    private fun getCurrentPositionSeconds(): Int =
        player?.let { (it.currentPosition / 1000).toInt() } ?: 0

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun AudioTrack.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(key)
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder().setTitle(title).setArtist(artist).build()
            )
            .build()

    private companion object {
        const val LOG_TAG = "AudioPlayer"
    }
}
