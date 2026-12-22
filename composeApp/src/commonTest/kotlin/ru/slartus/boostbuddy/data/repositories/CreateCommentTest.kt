package ru.slartus.boostbuddy.data.repositories

import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.components.post.PostViewItem
import ru.slartus.boostbuddy.components.post.withComment
import ru.slartus.boostbuddy.data.repositories.comments.buildCommentData
import ru.slartus.boostbuddy.data.repositories.comments.models.Comment
import ru.slartus.boostbuddy.data.repositories.comments.models.CommentsResponse
import ru.slartus.boostbuddy.data.repositories.comments.models.mapToCommentOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class CreateCommentTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun comment(id: Int): Comment = assertNotNull(
        json.decodeFromString<CommentsResponse.Comment>(
            """{"id":"c$id","intId":$id,"createdAt":1797930138,"author":{"id":1,"name":"Автор","avatarUrl":""},
                "data":[{"type":"text","content":"[\"Текст\",\"unstyled\",[]]","modificator":""}],"replyCount":0}"""
        ).mapToCommentOrNull()
    )

    // As sent by boosty.to for a comment of two lines.
    @Test
    fun linesBecomeBlocksOfTheWebClient() {
        val expected = """[{"type":"text","content":"[\"Раз\",\"unstyled\",[]]","modificator":""},""" +
            """{"type":"text","content":"","modificator":"BLOCK_END"},""" +
            """{"type":"text","content":"[\"Два\",\"unstyled\",[]]","modificator":""},""" +
            """{"type":"text","content":"","modificator":"BLOCK_END"}]"""
        assertEquals(expected, buildCommentData(" Раз\n\nДва \n"))
    }

    @Test
    fun quotesAndBackslashesSurviveBothJsonLevels() {
        val text = """Он сказал: "C:\temp" """.trim()
        val block = json.decodeFromString<List<Map<String, String>>>(buildCommentData(text)).first()
        assertEquals(text, json.parseToJsonElement(block.getValue("content")).let {
            json.decodeFromString<String>((it as kotlinx.serialization.json.JsonArray)[0].toString())
        })
    }

    @Test
    fun commentGoesLastAndReplyGoesToItsThread() {
        val items = listOf(PostViewItem.LoadMore, PostViewItem.CommentItem(comment(1)), PostViewItem.CommentItem(comment(2)))
        assertEquals(listOf("LoadMore", "c1", "c2", "c3"), items.withComment(comment(3), replyTo = null).map { it.id })
        val replied = items.withComment(comment(4), replyTo = comment(1)).filterIsInstance<PostViewItem.CommentItem>()
        assertEquals(listOf("c4"), replied[0].comment.replies.comments.map { it.id })
        assertEquals(0, replied[1].comment.replies.comments.size)
    }

    @Test
    fun commentBroughtByAReloadIsNotDuplicated() {
        val items = listOf(PostViewItem.CommentItem(comment(1)), PostViewItem.CommentItem(comment(3)))
        assertEquals(items, items.withComment(comment(3), replyTo = null))
        val replied = items.withComment(comment(4), replyTo = comment(1))
        assertEquals(replied, replied.withComment(comment(4), replyTo = comment(1)))
    }
}
