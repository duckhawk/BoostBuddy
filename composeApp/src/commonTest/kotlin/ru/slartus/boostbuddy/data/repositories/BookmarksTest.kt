package ru.slartus.boostbuddy.data.repositories

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.data.repositories.models.PostCount
import ru.slartus.boostbuddy.data.repositories.models.User
import ru.slartus.boostbuddy.ui.screens.blog.imageFileName
import ru.slartus.boostbuddy.ui.screens.blog.zoomedOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookmarksTest {
    private fun post(id: String) = Post(
        id = id,
        createdAt = 1,
        signedQuery = "",
        intId = 1,
        title = "Пост $id",
        data = emptyList(),
        teaser = emptyList(),
        user = User(name = "Автор", avatarUrl = null, blogUrl = "blog"),
        count = PostCount(likes = 0, comments = 0),
        poll = null,
        hasAccess = true,
    )

    @Test
    fun toggleAddsNewestFirstAndRemoves() {
        val added = toggleBookmark(toggleBookmark(emptyList(), post("a"), 1), post("b"), 2)
        assertEquals(listOf("b", "a"), added.map { it.postId })
        assertEquals(listOf("a"), toggleBookmark(added, post("b"), 3).map { it.postId })
    }

    @Test
    fun corruptValueIsEmpty() {
        assertTrue(decodeBookmarks(Json, "[{]").isEmpty())
    }

    // Offset equality tells -0.0 from 0.0.
    private fun assertOffset(expected: Offset, actual: Offset) =
        assertTrue((expected - actual).getDistance() < 0.01f, "expected $expected, actual $actual")

    @Test
    fun zoomKeepsThePointUnderTheFingersWithinTheEdges() {
        val size = IntSize(1000, 2000)
        assertOffset(Offset.Zero, zoomedOffset(Offset.Zero, Offset(500f, 1000f), Offset.Zero, 1f, 2f, size))
        // The point right of the center by 100 moves to 200 at x2, so the image shifts back by 100.
        assertOffset(Offset(-100f, 0f), zoomedOffset(Offset.Zero, Offset(600f, 1000f), Offset.Zero, 1f, 2f, size))
        assertOffset(Offset(500f, 1000f), zoomedOffset(Offset.Zero, Offset(500f, 1000f), Offset(9e5f, 9e5f), 2f, 2f, size))
        assertOffset(Offset.Zero, zoomedOffset(Offset(300f, 300f), Offset(1f, 1f), Offset.Zero, 2f, 1f, size))
    }

    @Test
    fun imageFileNames() {
        assertEquals("abc.jpg", imageFileName("https://images.boosty.to/image/abc?change_time=1"))
        assertEquals("a.png", imageFileName("https://host/a.png#x"))
    }
}
