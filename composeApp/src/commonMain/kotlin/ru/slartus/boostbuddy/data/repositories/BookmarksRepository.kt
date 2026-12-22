package ru.slartus.boostbuddy.data.repositories

import com.russhwolf.settings.ObservableSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.data.repositories.models.Post

@Serializable
data class Bookmark(
    val blogUrl: String,
    val postId: String,
    val title: String,
    val authorName: String,
    val avatarUrl: String? = null,
    val addedAt: Long,
)

/**
 * Bookmarked posts, newest first. Boosty has no bookmarks, so they are kept on the device; unlike
 * the watch history they survive a logout and are backed up. Main thread only.
 */
internal class BookmarksRepository(
    private val settings: ObservableSettings,
    private val json: Json,
) {
    private val _items = MutableStateFlow(decodeBookmarks(json, settings.getStringOrNull(KEY)))
    val items: StateFlow<List<Bookmark>> = _items.asStateFlow()

    fun toggle(post: Post, now: Long) = save(toggleBookmark(_items.value, post, now))

    fun remove(postId: String) = save(_items.value.filter { it.postId != postId })

    private fun save(items: List<Bookmark>) {
        _items.value = items
        settings.putString(KEY, json.encodeToString(items))
    }

    private companion object {
        const val KEY = "bookmarks"
    }
}

internal fun decodeBookmarks(json: Json, value: String?): List<Bookmark> =
    value?.let { runCatching { json.decodeFromString<List<Bookmark>>(it) }.getOrNull() }.orEmpty()

internal fun toggleBookmark(items: List<Bookmark>, post: Post, now: Long): List<Bookmark> =
    if (items.any { it.postId == post.id }) items.filter { it.postId != post.id }
    else listOf(
        Bookmark(
            blogUrl = post.user.blogUrl,
            postId = post.id,
            title = post.title,
            authorName = post.user.name,
            avatarUrl = post.user.avatarUrl,
            addedAt = now,
        )
    ) + items
