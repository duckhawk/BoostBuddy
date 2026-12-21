package ru.slartus.boostbuddy.data.repositories

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class WatchHistoryTest {
    @Test
    fun upsertMovesItemToFrontAndDeduplicates() {
        val old = item("same", watchedAt = 1)
        val result = upsertWatchHistory(listOf(old, item("other", 2)), item("same", 3))

        assertEquals(listOf("same", "other"), result.map { it.videoId })
        assertEquals(3, result.first().watchedAt)
    }

    @Test
    fun upsertCapsHistoryAtOneHundred() {
        val items = (0 until 100).map { item("$it", it.toLong()) }
        val result = upsertWatchHistory(items, item("new", 101))

        assertEquals(100, result.size)
        assertEquals("new", result.first().videoId)
        assertTrue(result.none { it.videoId == "99" })
    }

    @Test
    fun positionAndFinishedFormatting() {
        val current = item("video").copy(positionMs = 12 * 60_000L + 34_000L, durationMs = 20 * 60_000L)
        assertEquals("12:34", current.positionText())
        assertEquals(false, current.isFinished())
        assertTrue(current.copy(positionMs = current.durationMs - 30_000).isFinished())
    }

    @Test
    fun positionOverAnHourHasHours() {
        assertEquals("1:05:09", item("long").copy(positionMs = 3_909_000L).positionText())
        assertEquals("0:00", item("start").positionText())
    }

    @Test
    fun corruptJsonIsEmpty() {
        assertTrue(decodeWatchHistory(Json, "{not-json").isEmpty())
    }

    private fun item(id: String, watchedAt: Long = 0) = WatchHistoryItem(
        blogUrl = "blog",
        postId = "post",
        videoId = id,
        title = id,
        previewUrl = "preview",
        watchedAt = watchedAt,
    )
}
