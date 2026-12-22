package ru.slartus.boostbuddy.data.repositories

import com.russhwolf.settings.ObservableSettings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.data.repositories.models.Post

/**
 * Which feed posts the user has already seen in the app or was notified about. Used from the UI
 * and from the background check, so every read-modify-write is under one lock.
 */
internal class NewPostsTracker(
    private val settings: ObservableSettings,
    private val json: Json,
) {
    private val mutex = Mutex()

    /** Starts tracking: only posts published from [now] (epoch seconds) on are new. */
    suspend fun start(now: Long) = mutex.withLock { write(NewPostsState(since = now)) }

    /** Stops tracking; results of requests still in flight are ignored. */
    suspend fun reset() = mutex.withLock { settings.remove(KEY) }

    /** Epoch seconds from which posts are tracked, or null when not started. */
    suspend fun since(): Long? = mutex.withLock { read()?.since }

    suspend fun markSeen(posts: List<Post>) {
        claimNew(posts)
    }

    /** Returns the posts not seen before, oldest first, and marks them seen. */
    suspend fun claimNew(posts: List<Post>): List<Post> = mutex.withLock {
        val state = read() ?: return@withLock emptyList()
        val new = state.findNew(posts)
        if (new.isNotEmpty()) write(state.markSeen(new))
        new
    }

    /** Forgets everything older than [since] to keep the state small. */
    suspend fun advance(since: Long) = mutex.withLock {
        val state = read() ?: return@withLock
        if (since > state.since) write(state.advance(since))
    }

    private fun read(): NewPostsState? =
        settings.getStringOrNull(KEY)?.let { runCatching { json.decodeFromString<NewPostsState>(it) }.getOrNull() }

    private fun write(state: NewPostsState) = settings.putString(KEY, json.encodeToString(state))

    private companion object {
        const val KEY = "new_posts"
    }
}

/** @property seen post id to its publish time. */
@Serializable
internal data class NewPostsState(
    val since: Long,
    val seen: Map<String, Long> = emptyMap(),
) {
    fun findNew(posts: List<Post>): List<Post> =
        posts.filter { it.publishedAt >= since && it.id !in seen }
            .distinctBy { it.id }
            .sortedBy { it.publishedAt }

    fun markSeen(posts: List<Post>): NewPostsState =
        copy(seen = seen + posts.associate { it.id to it.publishedAt })

    fun advance(since: Long): NewPostsState =
        NewPostsState(since = since, seen = seen.filterValues { it >= since })
}
