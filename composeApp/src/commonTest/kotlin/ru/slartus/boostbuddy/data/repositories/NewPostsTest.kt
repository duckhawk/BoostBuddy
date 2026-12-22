package ru.slartus.boostbuddy.data.repositories

import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.data.repositories.models.PostCount
import ru.slartus.boostbuddy.data.repositories.models.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewPostsTest {
    private fun post(id: String, publishedAt: Long) = Post(
        id = id,
        createdAt = 1,
        signedQuery = "",
        intId = 1,
        title = "",
        data = emptyList(),
        teaser = emptyList(),
        user = User(name = "Автор", avatarUrl = null, blogUrl = "blog"),
        count = PostCount(likes = 0, comments = 0),
        poll = null,
        hasAccess = true,
        publishedAt = publishedAt,
    )

    @Test
    fun withoutABaselineNothingIsNew() {
        assertTrue(findNewPosts(listOf(post("a", 100)), lastSeenAt = 0).isEmpty())
    }

    @Test
    fun newerPostsAreReportedOldestFirst() {
        val posts = listOf(post("c", 300), post("b", 200), post("a", 100), post("c", 300))
        assertEquals(listOf("b", "c"), findNewPosts(posts, lastSeenAt = 100).map { it.id })
    }
}
