package ru.slartus.boostbuddy.utils

import kotlinx.coroutines.CoroutineScope

expect class AudioPlayer(
    platformConfiguration: PlatformConfiguration,
    coroutineScope: CoroutineScope,
    listener: AudioPlayerStateListener
) {
    /** Starts [track] from [startPosition] seconds at [speed]. */
    fun play(track: AudioTrack, startPosition: Int, speed: Float)
    fun pause()
    fun resume()
    fun release()
    fun seekTo(position: Int)
    fun setSpeed(speed: Float)
}

/** @property key stable id of the track; [url] is signed and changes over time. */
data class AudioTrack(
    val key: String,
    val url: String,
    val title: String,
    val artist: String? = null,
)

interface AudioPlayerStateListener {
    fun onStateChanged(state: AudioPlayerState)
}

sealed class AudioPlayerState {
    data object Idle : AudioPlayerState()
    data object Prepared : AudioPlayerState()
    data object Preparing : AudioPlayerState()
    data object Starting : AudioPlayerState()
    data class Playing(val position: Int) : AudioPlayerState()
    data class Paused(val position: Int) : AudioPlayerState()
    data object Stopped : AudioPlayerState()
    data object Completed : AudioPlayerState()
    data object Error : AudioPlayerState()
}
