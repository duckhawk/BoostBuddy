package ru.slartus.boostbuddy.data.repositories

import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.data.api.model.RemotePostResponse
import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.data.repositories.models.canLike
import ru.slartus.boostbuddy.data.repositories.models.withLiked
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PostLikeTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun post(extra: String): Post {
        val response = json.decodeFromString<RemotePostResponse.Post>(
            """{"id":"p","int_id":1,"createdAt":1746733045,"user":{"name":"Автор"},
               "count":{"likes":11,"comments":2}$extra}"""
        )
        return assertNotNull(response.mapToPostOrNull())
    }

    @Test
    fun heartReactionIsLike() {
        val post = post(""","isLiked":true,"reacted":{"actor":"heart"}""")
        assertTrue(post.isLiked)
        assertEquals(11, post.count.likes)
    }

    @Test
    fun otherReactionIsNotLike() {
        assertFalse(post(""","isLiked":true,"reacted":{"actor":"fire"}""").isLiked)
    }

    @Test
    fun fallsBackToIsLikedWithoutReacted() {
        assertTrue(post(""","isLiked":true""").isLiked)
        assertFalse(post("").isLiked)
    }

    @Test
    fun reactionsDisabledOrNoAccessCannotBeLiked() {
        assertTrue(post("").canLike)
        assertFalse(post(""","reactionsDisabled":true""").canLike)
        assertFalse(post(""","hasAccess":false""").canLike)
    }

    @Test
    fun withLikedUpdatesCounter() {
        val post = post("")
        val liked = post.withLiked(true)
        assertTrue(liked.isLiked)
        assertEquals(12, liked.count.likes)
        val unliked = liked.withLiked(false)
        assertFalse(unliked.isLiked)
        assertEquals(11, unliked.count.likes)
        assertSame(post, post.withLiked(false))
    }

    @Test
    fun withLikedNeverGoesNegative() {
        val post = post(""","isLiked":true""").let { it.copy(count = it.count.copy(likes = 0)) }
        assertEquals(0, post.withLiked(false).count.likes)
    }
}
