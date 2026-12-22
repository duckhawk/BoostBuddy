package ru.slartus.boostbuddy.data.repositories

import com.russhwolf.settings.ObservableSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where the user stopped in audio tracks (seconds) and the preferred speed; device-local. */
internal class AudioProgressRepository(
    private val settings: ObservableSettings,
    private val json: Json,
) {
    private var items: List<AudioProgress> = decodeAudioProgress(json, settings.getStringOrNull(KEY))

    var speed: Float
        get() = settings.getFloat(SPEED_KEY, 1f)
        set(value) = settings.putFloat(SPEED_KEY, value)

    fun position(trackKey: String): Int =
        items.firstOrNull { it.key == trackKey }?.position ?: 0

    fun save(trackKey: String, position: Int) {
        items = updateAudioProgress(items, trackKey, position)
        settings.putString(KEY, json.encodeToString(items))
    }

    fun clear() {
        items = emptyList()
        settings.remove(KEY)
    }

    private companion object {
        const val KEY = "audio_progress"
        const val SPEED_KEY = "audio_speed"
    }
}

@Serializable
internal data class AudioProgress(val key: String, val position: Int)

private const val MAX_ITEMS = 100

internal fun decodeAudioProgress(json: Json, value: String?): List<AudioProgress> =
    value?.let { runCatching { json.decodeFromString<List<AudioProgress>>(it) }.getOrNull() }.orEmpty()

/** Newest first; position 0 (finished or restarted) forgets the track. */
internal fun updateAudioProgress(items: List<AudioProgress>, key: String, position: Int): List<AudioProgress> {
    val others = items.filter { it.key != key }
    return if (position <= 0) others else (listOf(AudioProgress(key, position)) + others).take(MAX_ITEMS)
}
