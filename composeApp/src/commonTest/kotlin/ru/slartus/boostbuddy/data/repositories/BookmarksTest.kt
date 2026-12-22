package ru.slartus.boostbuddy.data.repositories

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.data.repositories.models.PostCount
import ru.slartus.boostbuddy.data.repositories.models.User
import ru.slartus.boostbuddy.ui.screens.blog.imageFileName
import ru.slartus.boostbuddy.ui.screens.blog.imageMimeType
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
        assertOffset(Offset.Zero, zoomedOffset(Offset.Zero, Offset(500f, 1000f), Offset.Zero, 1f, 2f, size, size.toSize()))
        // The point right of the center by 100 moves to 200 at x2, so the image shifts back by 100.
        assertOffset(Offset(-100f, 0f), zoomedOffset(Offset.Zero, Offset(600f, 1000f), Offset.Zero, 1f, 2f, size, size.toSize()))
        assertOffset(Offset(500f, 1000f), zoomedOffset(Offset.Zero, Offset(500f, 1000f), Offset(9e5f, 9e5f), 2f, 2f, size, size.toSize()))
        assertOffset(Offset.Zero, zoomedOffset(Offset(300f, 300f), Offset(1f, 1f), Offset.Zero, 2f, 1f, size, size.toSize()))
    }

    @Test
    fun wideImageOnATallScreenIsNotDraggedOffIt() {
        val size = IntSize(1000, 2000)
        val image = Size(1600f, 900f)
        // Fitted to 1000x562.5; at x4 it is 4000x2250.
        val far = Offset(9e5f, 9e5f)
        assertOffset(Offset(1500f, 125f), zoomedOffset(Offset.Zero, Offset(500f, 1000f), far, 4f, 4f, size, image))
        // At x2 it is still lower than the screen: centered vertically.
        assertOffset(Offset(500f, 0f), zoomedOffset(Offset.Zero, Offset(500f, 1000f), far, 2f, 2f, size, image))
    }

    @Test
    fun imageFileNames() {
        assertEquals("abc.jpg", imageFileName("https://images.boosty.to/image/abc?change_time=1"))
        assertEquals("a.png", imageFileName("https://host/a.png#x"))
        assertEquals("image/png", imageMimeType("https://host/a.png#x"))
        assertEquals("image/jpeg", imageMimeType("https://host/abc"))
    }
}
