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
    fun onlyPostsFromTheStartOnAreNewOldestFirst() {
        val posts = listOf(post("c", 300), post("b", 200), post("a", 100), post("c", 300))
        assertEquals(listOf("b", "c"), NewPostsState(since = 200).findNew(posts).map { it.id })
    }

    @Test
    fun seeingANewerPostDoesNotHideAnOlderUnseenOne() {
        val state = NewPostsState(since = 100).markSeen(listOf(post("newer", 300)))
        assertEquals(listOf("older"), state.findNew(listOf(post("newer", 300), post("older", 299))).map { it.id })
    }

    @Test
    fun postsOfTheSameSecondAreDistinguishedById() {
        val state = NewPostsState(since = 100).markSeen(listOf(post("a", 200)))
        assertEquals(listOf("b"), state.findNew(listOf(post("a", 200), post("b", 200))).map { it.id })
    }

    @Test
    fun advanceForgetsOnlyOlderPosts() {
        val state = NewPostsState(since = 100).markSeen(listOf(post("a", 150), post("b", 250))).advance(200)
        assertEquals(mapOf("b" to 250L), state.seen)
        assertTrue(state.findNew(listOf(post("a", 150), post("b", 250))).isEmpty())
    }
}
