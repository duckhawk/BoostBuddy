package ru.slartus.boostbuddy.data.repositories

import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.utils.AUDIO_SPEEDS
import ru.slartus.boostbuddy.utils.nextAudioSpeed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioProgressTest {
    @Test
    fun latestTrackIsFirstAndUnique() {
        val items = updateAudioProgress(updateAudioProgress(emptyList(), "a", 10), "b", 20)
        assertEquals(
            listOf(AudioProgress("a", 30), AudioProgress("b", 20)),
            updateAudioProgress(items, "a", 30)
        )
    }

    @Test
    fun finishedTrackIsForgotten() {
        assertTrue(updateAudioProgress(listOf(AudioProgress("a", 10)), "a", 0).isEmpty())
    }

    @Test
    fun historyIsCapped() {
        val items = (1..150).fold(emptyList<AudioProgress>()) { acc, i -> updateAudioProgress(acc, "$i", i) }
        assertEquals(100, items.size)
        assertEquals("150", items.first().key)
    }

    @Test
    fun corruptValueIsEmpty() {
        assertTrue(decodeAudioProgress(Json, "{oops").isEmpty())
    }

    @Test
    fun speedsCycleAndUnknownFallsBackToFirst() {
        assertEquals(AUDIO_SPEEDS, generateSequence(1f, ::nextAudioSpeed).take(AUDIO_SPEEDS.size).toList())
        assertEquals(1f, nextAudioSpeed(AUDIO_SPEEDS.last()))
        assertEquals(1f, nextAudioSpeed(3f))
    }
}
