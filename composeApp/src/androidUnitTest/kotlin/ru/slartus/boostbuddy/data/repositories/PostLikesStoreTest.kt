package ru.slartus.boostbuddy.data.repositories

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.data.repositories.models.PostCount
import ru.slartus.boostbuddy.data.repositories.models.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PostLikesStoreTest {
    private val post = Post(
        id = "p",
        createdAt = 0,
        signedQuery = "",
        intId = 1,
        title = "",
        data = emptyList(),
        teaser = emptyList(),
        user = User(name = "Автор", avatarUrl = null, blogUrl = "blog"),
        count = PostCount(likes = 5, comments = 0),
        poll = null,
        hasAccess = true,
    )

    private class FakeServer {
        val calls = mutableListOf<Boolean>()
        private val responses = ArrayDeque<CompletableDeferred<Result<Unit>>>()
        val pending: Int get() = responses.size

        // Like fetchOrError behind PostRepository.setLiked: every exception, cancellation
        // included, comes back as a failure.
        @Suppress("TooGenericExceptionCaught")
        suspend fun send(blogUrl: String, postId: String, liked: Boolean): Result<Unit> =
            try {
                calls += liked
                val response = CompletableDeferred<Result<Unit>>()
                responses.addLast(response)
                response.await()
            } catch (e: Throwable) {
                Result.failure(e)
            }

        fun succeed() = responses.removeFirst().complete(Result.success(Unit))
        fun fail() = responses.removeFirst().complete(Result.failure(IllegalStateException("network")))
    }

    private class Env(
        val store: PostLikesStore,
        val server: FakeServer,
        val token: MutableStateFlow<String?>,
    )

    /** Lets the store's coroutines run to their next suspension point. */
    private suspend fun settle() = repeat(10) { yield() }

    private fun test(block: suspend CoroutineScope.(Env) -> Unit) = runBlocking {
        val server = FakeServer()
        val token = MutableStateFlow<String?>("token")
        val job = Job(coroutineContext[Job])
        val store = PostLikesStore(
            sendLike = server::send,
            scope = CoroutineScope(coroutineContext + job),
            sessionToken = token,
        )
        settle()
        block(Env(store, server, token))
        job.cancelAndJoin()
    }

    @Test
    fun likeIsShownImmediatelyAndKeptOnSuccess() = test { env ->
        env.store.toggle(post)
        assertTrue(env.store.apply(post).isLiked)
        assertEquals(6, env.store.apply(post).count.likes)
        settle()
        env.server.succeed()
        settle()
        assertTrue(env.store.apply(post).isLiked)
        assertEquals(listOf(true), env.server.calls)
    }

    @Test
    fun staleServerDataDoesNotHideTheLike() = test { env ->
        env.store.toggle(post)
        settle()
        env.server.succeed()
        settle()
        // A refresh that raced with the request still reports the post as not liked.
        assertTrue(env.store.apply(post).isLiked)
        // Fresh data that already includes the like is not counted twice.
        val fresh = post.copy(isLiked = true, count = PostCount(likes = 6, comments = 0))
        assertEquals(6, env.store.apply(fresh).count.likes)
    }

    @Test
    fun failureRestoresTheConfirmedState() = test { env ->
        env.store.toggle(post)
        settle()
        env.server.fail()
        settle()
        assertFalse(env.store.apply(post).isLiked)
        assertEquals(5, env.store.apply(post).count.likes)
    }

    @Test
    fun oneRequestAtATimeAndTheLastChoiceWins() = test { env ->
        env.store.toggle(post)
        settle()
        env.store.toggle(env.store.apply(post))
        assertFalse(env.store.apply(post).isLiked)
        settle()
        assertEquals(listOf(true), env.server.calls)
        assertEquals(1, env.server.pending)
        env.server.succeed()
        settle()
        // The server now has the like, the user wants it removed: one more request.
        assertEquals(listOf(true, false), env.server.calls)
        env.server.succeed()
        settle()
        assertEquals(0, env.server.pending)
        assertFalse(env.store.apply(post).isLiked)
    }

    @Test
    fun tapsThatCancelOutWhileARequestIsInFlightSendNothingMore() = test { env ->
        env.store.toggle(post)
        settle()
        env.store.toggle(env.store.apply(post))
        env.store.toggle(env.store.apply(post))
        settle()
        env.server.succeed()
        settle()
        assertEquals(listOf(true), env.server.calls)
        assertTrue(env.store.apply(post).isLiked)
    }

    @Test
    fun twoFailuresDoNotLeaveAnUnconfirmedLike() = test { env ->
        env.store.toggle(post)
        settle()
        env.store.toggle(env.store.apply(post))
        settle()
        env.server.fail()
        settle()
        assertEquals(0, env.server.pending)
        assertFalse(env.store.apply(post).isLiked)
        assertEquals(listOf(true), env.server.calls)
    }

    @Test
    fun logoutCancelsPendingRequestsAndForgetsLikes() = test { env ->
        env.store.toggle(post)
        settle()
        env.store.toggle(env.store.apply(post))
        settle()
        assertEquals(listOf(true), env.server.calls)
        env.token.value = null
        settle()
        assertFalse(env.store.apply(post).isLiked)
        assertTrue(env.store.likes.value.isEmpty())
        // Another user logs in: nothing of the previous session is sent.
        env.token.value = "other user"
        settle()
        assertEquals(listOf(true), env.server.calls)
    }

    @Test
    fun explicitResetWorksEvenIfTheTokenFlowConflatesLogoutAndLogin() = test { env ->
        env.store.toggle(post)
        settle()
        env.store.toggle(env.store.apply(post))
        env.store.reset()
        env.token.value = null
        env.token.value = "other user"
        settle()
        assertFalse(env.store.apply(post).isLiked)
        assertTrue(env.store.likes.value.isEmpty())
        env.server.succeed()
        settle()
        assertEquals(listOf(true), env.server.calls)
    }

    @Test
    fun tapsThatCancelOutBeforeAnyRequestSendNothing() = test { env ->
        env.store.toggle(post)
        env.store.toggle(env.store.apply(post))
        settle()
        assertTrue(env.server.calls.isEmpty())
        assertFalse(env.store.apply(post).isLiked)
    }

    @Test
    fun postsThatCannotBeLikedAreIgnored() = test { env ->
        val noAccess = post.copy(hasAccess = false)
        env.store.toggle(noAccess)
        settle()
        assertFalse(env.store.apply(noAccess).isLiked)
        assertTrue(env.server.calls.isEmpty())
    }
}
