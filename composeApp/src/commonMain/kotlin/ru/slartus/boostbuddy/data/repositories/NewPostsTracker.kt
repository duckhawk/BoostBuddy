package ru.slartus.boostbuddy.data.repositories

import com.russhwolf.settings.ObservableSettings
import ru.slartus.boostbuddy.data.repositories.models.Post

/** Remembers the newest feed post the user has seen or was notified about. */
internal class NewPostsTracker(private val settings: ObservableSettings) {
    /** Posts newer than the last seen one, oldest first; empty until there is a baseline. */
    fun findNew(posts: List<Post>): List<Post> = findNewPosts(posts, settings.getLong(KEY, 0))

    fun markSeen(posts: List<Post>) {
        val newest = posts.maxOfOrNull { it.publishedAt } ?: return
        if (newest > settings.getLong(KEY, 0)) settings.putLong(KEY, newest)
    }

    fun reset() = settings.remove(KEY)

    private companion object {
        const val KEY = "last_seen_post_at"
    }
}

internal fun findNewPosts(posts: List<Post>, lastSeenAt: Long): List<Post> =
    if (lastSeenAt <= 0) emptyList()
    else posts.filter { it.publishedAt > lastSeenAt }.distinctBy { it.id }.sortedBy { it.publishedAt }
