package ru.slartus.boostbuddy.data.repositories

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.data.repositories.models.canLike
import ru.slartus.boostbuddy.data.repositories.models.withLiked
import kotlin.coroutines.coroutineContext

/**
 * The user's own like/unlike actions for the auth session, shared by every screen.
 *
 * Screens show posts through [apply], so a like is the same in the feed, the blog and the post
 * screen and survives a refresh that raced with the request.
 *
 * Per post there is at most one request in flight: after each response the next request is
 * sent only if the user's latest choice still differs from what the server confirmed, so the
 * server ends up in the last chosen state. A failed request restores the last confirmed state.
 * Logout cancels everything and forgets the overrides: the auth screens call [reset] explicitly,
 * and a null [sessionToken] does the same as a fallback (a StateFlow may conflate a quick
 * logout + login, so it is not relied upon alone).
 *
 * Not thread-safe by design: [scope] must be single-threaded (the main thread) and [toggle] is
 * called from the UI.
 */
internal class PostLikesStore(
    private val sendLike: suspend (blogUrl: String, postId: String, liked: Boolean) -> Result<Unit>,
    private val scope: CoroutineScope,
    sessionToken: Flow<String?>,
) {
    private class Entry(var desired: Boolean, var confirmed: Boolean) {
        var sync: Job? = null
    }

    private val entries = mutableMapOf<String, Entry>()
    private val _likes = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    /** postId → liked, for the posts the user liked or unliked in this session. */
    val likes: StateFlow<Map<String, Boolean>> = _likes.asStateFlow()

    init {
        scope.launch {
            sessionToken.collect { token -> if (token == null) reset() }
        }
    }

    fun apply(post: Post): Post = _likes.value[post.id]?.let { post.withLiked(it) } ?: post

    fun toggle(post: Post) {
        val current = apply(post)
        if (!current.canLike) return
        val entry = entries.getOrPut(post.id) {
            Entry(desired = current.isLiked, confirmed = current.isLiked)
        }
        entry.desired = !current.isLiked
        publish()
        if (entry.sync?.isActive != true) {
            entry.sync = scope.launch { sync(post.user.blogUrl, post.id, entry) }
        }
    }

    private suspend fun sync(blogUrl: String, postId: String, entry: Entry) {
        while (entry.desired != entry.confirmed) {
            val target = entry.desired
            val result = sendLike(blogUrl, postId, target)
            // The request may have been cancelled by a logout; fetchOrError reports that as a failure.
            coroutineContext.ensureActive()
            if (result.isFailure) {
                entry.desired = entry.confirmed
                publish()
                return
            }
            entry.confirmed = target
        }
    }

    private fun publish() {
        _likes.value = entries.mapValues { it.value.desired }
    }

    fun reset() {
        entries.values.forEach { it.sync?.cancel() }
        entries.clear()
        publish()
    }
}
