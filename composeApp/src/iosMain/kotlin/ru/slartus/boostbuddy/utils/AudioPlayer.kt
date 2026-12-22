package ru.slartus.boostbuddy.utils

import kotlinx.coroutines.CoroutineScope

actual class AudioPlayer actual constructor(
    platformConfiguration: PlatformConfiguration,
    coroutineScope: CoroutineScope,
    listener: AudioPlayerStateListener
){
    actual fun play(track: AudioTrack, startPosition: Int, speed: Float) {

    }

    actual fun pause() {

    }

    actual fun resume() {

    }

    actual fun release() {

    }

    actual fun seekTo(position: Int) {
    }

    actual fun setSpeed(speed: Float) {
    }
}