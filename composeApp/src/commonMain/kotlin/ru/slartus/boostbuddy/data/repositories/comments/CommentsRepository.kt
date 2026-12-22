package ru.slartus.boostbuddy.data.repositories.comments

import io.ktor.client.call.body
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import ru.slartus.boostbuddy.data.api.BoostyApi
import ru.slartus.boostbuddy.data.repositories.comments.models.Comment
import ru.slartus.boostbuddy.data.repositories.comments.models.Comments
import ru.slartus.boostbuddy.data.repositories.comments.models.CommentsResponse
import ru.slartus.boostbuddy.data.repositories.comments.models.mapToCommentOrNull
import ru.slartus.boostbuddy.data.repositories.comments.models.mapToComments
import ru.slartus.boostbuddy.utils.fetchOrError

internal class CommentsRepository(
    private val boostyApi: BoostyApi,
) {
    suspend fun getComments(
        url: String,
        postId: String,
        offsetId: Int?,
        parentCommentId: Int? = null
    ): Result<Comments> =
        fetchOrError {
            val response: CommentsResponse =
                boostyApi.comments(url, postId, offsetId, parentCommentId).body()

            response.mapToComments()
        }

    suspend fun createComment(
        url: String,
        postId: String,
        text: String,
        replyTo: Int?
    ): Result<Comment> =
        fetchOrError {
            val response: CommentsResponse.Comment =
                boostyApi.createComment(url, postId, buildCommentData(text), replyTo).body()

            response.mapToCommentOrNull() ?: error("Ошибка данных")
        }
}

/**
 * Plain text in Boosty's block format, as the web client sends it: a text block and a BLOCK_END
 * marker per line. Blank lines are dropped.
 */
internal fun buildCommentData(text: String): String = buildJsonArray {
    text.trim().lines().map { it.trimEnd() }.filter { it.isNotEmpty() }.forEach { line ->
        val content = buildJsonArray {
            add(line)
            add("unstyled")
            addJsonArray { }
        }
        addTextBlock(content = content.toString(), modificator = "")
        addTextBlock(content = "", modificator = "BLOCK_END")
    }
}.toString()

private fun JsonArrayBuilder.addTextBlock(content: String, modificator: String) = addJsonObject {
    put("type", "text")
    put("content", content)
    put("modificator", modificator)
}
