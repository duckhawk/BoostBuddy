package ru.slartus.boostbuddy.utils

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ru.slartus.boostbuddy.data.repositories.AudioProgressRepository
import kotlin.math.abs

/** Main thread only: called from the UI and from the player's main-thread callbacks. */
internal class AudioPlayerHolder(
    private val platformConfiguration: PlatformConfiguration,
    private val progressRepository: AudioProgressRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow(AudioPlaybackState(speed = progressRepository.speed))
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()
    private var savedPosition = 0

    private val listener = object : AudioPlayerStateListener {
        override fun onStateChanged(state: AudioPlayerState) {
            _state.update { it.copy(state = state) }
            saveProgress(state)
        }
    }

    private val player: AudioPlayer by lazy {
        AudioPlayer(platformConfiguration, scope, listener)
    }

    /** Where playback of the track will start from, in seconds. */
    fun startPosition(trackKey: String): Int = progressRepository.position(trackKey)

    fun play(track: AudioTrack) {
        val current = _state.value
        if (current.trackKey == track.key) {
            when (current.state) {
                is AudioPlayerState.Playing,
                AudioPlayerState.Preparing,
                AudioPlayerState.Prepared,
                AudioPlayerState.Starting -> return

                is AudioPlayerState.Paused -> {
                    player.resume()
                    return
                }

                AudioPlayerState.Completed,
                AudioPlayerState.Error,
                AudioPlayerState.Idle,
                AudioPlayerState.Stopped -> Unit
            }
        } else if (current.state.isActive) {
            // Reports Paused for the old track, which also saves its position.
            player.pause()
        }
        savedPosition = progressRepository.position(track.key)
        _state.update { AudioPlaybackState(trackKey = track.key, speed = it.speed) }
        player.play(track, startPosition = savedPosition, speed = _state.value.speed)
    }

    fun pause(trackKey: String) {
        if (_state.value.trackKey != trackKey) return
        player.pause()
    }

    fun resume(trackKey: String) {
        if (_state.value.trackKey != trackKey) return
        player.resume()
    }

    fun seekTo(trackKey: String, positionSeconds: Int) {
        if (_state.value.trackKey != trackKey) return
        player.seekTo(positionSeconds)
    }

    /** Switches to the next speed; applies to every track. */
    fun nextSpeed() {
        val speed = nextAudioSpeed(_state.value.speed)
        progressRepository.speed = speed
        _state.update { it.copy(speed = speed) }
        if (_state.value.trackKey != null) player.setSpeed(speed)
    }

    /** Logout: stop and forget what was played. */
    fun reset() {
        if (_state.value.trackKey != null) player.release()
        progressRepository.clear()
        savedPosition = 0
        _state.update { AudioPlaybackState(speed = it.speed) }
    }

    private fun saveProgress(state: AudioPlayerState) {
        val trackKey = _state.value.trackKey ?: return
        when (state) {
            is AudioPlayerState.Playing ->
                if (abs(state.position - savedPosition) >= SAVE_INTERVAL_SECONDS) save(trackKey, state.position)

            is AudioPlayerState.Paused -> if (state.position != savedPosition) save(trackKey, state.position)
            AudioPlayerState.Completed -> save(trackKey, 0)
            else -> Unit
        }
    }

    private fun save(trackKey: String, position: Int) {
        savedPosition = position
        progressRepository.save(trackKey, position)
    }

    private companion object {
        const val SAVE_INTERVAL_SECONDS = 10
    }
}

internal val AUDIO_SPEEDS = listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 0.75f)

internal fun nextAudioSpeed(current: Float): Float =
    AUDIO_SPEEDS[(AUDIO_SPEEDS.indexOf(current) + 1) % AUDIO_SPEEDS.size]

data class AudioPlaybackState(
    val trackKey: String? = null,
    val state: AudioPlayerState = AudioPlayerState.Idle,
    val speed: Float = 1f,
)

private val AudioPlayerState.isActive: Boolean
    get() = when (this) {
        is AudioPlayerState.Playing,
        is AudioPlayerState.Paused,
        AudioPlayerState.Prepared,
        AudioPlayerState.Preparing,
        AudioPlayerState.Starting -> true

        AudioPlayerState.Completed,
        AudioPlayerState.Error,
        AudioPlayerState.Idle,
        AudioPlayerState.Stopped -> false
    }
