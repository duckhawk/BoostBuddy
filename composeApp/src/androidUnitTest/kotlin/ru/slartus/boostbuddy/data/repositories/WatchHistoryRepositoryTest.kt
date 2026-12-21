package ru.slartus.boostbuddy.data.repositories

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchHistoryRepositoryTest {
    private val json = Json { ignoreUnknownKeys = true }

    private class FakeStorage(var value: String? = null) : WatchHistoryStorage {
        val writes = mutableListOf<String?>()
        override fun read(): String? = value
        override fun write(value: String?) {
            this.value = value
            writes += value
        }
    }

    private suspend fun settle() = repeat(10) { yield() }

    private fun test(
        storage: FakeStorage = FakeStorage(),
        block: suspend CoroutineScope.(WatchHistoryRepository, FakeStorage) -> Unit,
    ) = runBlocking {
        val job = Job(coroutineContext[Job])
        val repository = WatchHistoryRepository(storage, json, CoroutineScope(coroutineContext + job))
        settle()
        block(repository, storage)
        job.cancelAndJoin()
    }

    private fun item(id: String, position: Long = 0) = WatchHistoryItem(
        blogUrl = "blog",
        postId = "post",
        videoId = id,
        title = id,
        previewUrl = "preview",
        positionMs = position,
        watchedAt = 0,
    )

    @Test
    fun loadsStoredHistory() {
        val stored = FakeStorage(json.encodeToString(listOf(item("a"), item("b"))))
        test(stored) { repository, storage ->
            assertEquals(listOf("a", "b"), repository.items.value.map { it.videoId })
            assertTrue(storage.writes.isEmpty())
        }
    }

    @Test
    fun clearRightAfterCreationIsStored() = runBlocking {
        val storage = FakeStorage(json.encodeToString(listOf(item("a"))))
        val job = Job(coroutineContext[Job])
        val repository = WatchHistoryRepository(storage, json, CoroutineScope(coroutineContext + job))
        repository.clear()
        settle()
        assertNull(storage.value)
        job.cancelAndJoin()
    }

    @Test
    fun upsertRightAfterCreationIsStored() = runBlocking {
        val storage = FakeStorage()
        val job = Job(coroutineContext[Job])
        val repository = WatchHistoryRepository(storage, json, CoroutineScope(coroutineContext + job))
        repository.upsert(item("a"))
        settle()
        assertEquals(listOf("a"), decodeWatchHistory(json, storage.value).map { it.videoId })
        job.cancelAndJoin()
    }

    @Test
    fun corruptStorageStartsEmpty() = test(FakeStorage("{not json")) { repository, _ ->
        assertTrue(repository.items.value.isEmpty())
    }

    @Test
    fun changesApplyImmediatelyAndTheLatestSnapshotIsStored() = test { repository, storage ->
        repository.upsert(item("a", 1_000))
        repository.upsert(item("b"))
        repository.upsert(item("a", 2_000))
        assertEquals(listOf("a", "b"), repository.items.value.map { it.videoId })
        assertEquals(2_000, repository.find("a")?.positionMs)
        settle()
        assertEquals(repository.items.value, decodeWatchHistory(json, storage.value))
    }

    @Test
    fun clearWinsOverEarlierUpdates() = test { repository, storage ->
        repository.upsert(item("a"))
        repository.upsert(item("a", 10_000))
        repository.clear()
        settle()
        assertTrue(repository.items.value.isEmpty())
        assertNull(storage.value)
    }

    @Test
    fun updatesAfterClearAreKeptInOrder() = test { repository, storage ->
        repository.upsert(item("a"))
        repository.clear()
        repository.upsert(item("b"))
        settle()
        assertEquals(listOf("b"), decodeWatchHistory(json, storage.value).map { it.videoId })
    }

    @Test
    fun removeDropsOnlyThatVideo() = test { repository, storage ->
        repository.upsert(item("a"))
        repository.upsert(item("b"))
        repository.remove("a")
        settle()
        assertEquals(listOf("b"), repository.items.value.map { it.videoId })
        assertEquals(listOf("b"), decodeWatchHistory(json, storage.value).map { it.videoId })
    }
}
