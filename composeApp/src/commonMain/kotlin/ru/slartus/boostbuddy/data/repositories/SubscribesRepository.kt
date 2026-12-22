package ru.slartus.boostbuddy.data.repositories

import io.ktor.client.call.body
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.Serializable
import ru.slartus.boostbuddy.data.api.BoostyApi
import ru.slartus.boostbuddy.data.api.model.RemoteSearchBlogsResponse
import ru.slartus.boostbuddy.utils.fetchOrError

internal class SubscribesRepository(
    private val boostyApi: BoostyApi
) {
    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when the user subscribed or unsubscribed somewhere in the app. */
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    fun notifyChanged() {
        _changes.tryEmit(Unit)
    }

    suspend fun getSubscribes(): Result<List<SubscribeItem>> =
        fetchOrError {
            val response: SubscribesResponse = boostyApi.subscribes(
                limit = 30,
                withFollow = true
            ).body()

            response.data?.mapNotNull { it.toSubscribeItemOrNull() } ?: emptyList()
        }

    suspend fun searchBlogs(query: String): Result<List<Blog>> =
        fetchOrError {
            boostyApi.searchBlogs(query = query, limit = SEARCH_BLOGS_LIMIT).toBlogs()
        }

    suspend fun getMyBlog(blogUrl: String): Result<Blog?> =
        fetchOrError {
            val info = boostyApi.blogInfo(blogUrl)
            val title = info.title ?: return@fetchOrError null
            val owner = info.owner ?: return@fetchOrError null
            val ownerName = owner.name ?: return@fetchOrError null

            val posts = boostyApi.blogPosts(
                blog = blogUrl,
                limit = 1,
                offset = null,
                commentsLimit = 0,
                replyLimit = 0,
                isOnlyAllowed = null,
                fromTimestamp = null,
                toTimestamp = null,
                tagsIds = null,
                onlyBought = null,
            )
            if (posts.data.isNullOrEmpty()) return@fetchOrError null

            Blog(
                title = title,
                blogUrl = blogUrl,
                owner = Owner(name = ownerName, avatarUrl = owner.avatarUrl),
            )
        }
}

private const val SEARCH_BLOGS_LIMIT = 30

/** Results without a blog URL or owner name cannot be opened and are dropped. */
internal fun RemoteSearchBlogsResponse.toBlogs(): List<Blog> =
    data?.searchBlogs?.mapNotNull { it.blog?.toBlogOrNull() }.orEmpty()

private fun RemoteSearchBlogsResponse.Blog.toBlogOrNull(): Blog? {
    val ownerName = owner?.name?.takeIf { it.isNotBlank() } ?: return null
    return Blog(
        title = title.orEmpty(),
        blogUrl = blogUrl?.takeIf { it.isNotBlank() } ?: return null,
        owner = Owner(name = ownerName, avatarUrl = owner.avatarUrl),
    )
}

private fun SubscribesResponse.Data.toSubscribeItemOrNull(): SubscribeItem? {
    val responseBlog = blog ?: return null
    val blog = Blog(
        title = responseBlog.title ?: return null,
        blogUrl = responseBlog.blogUrl ?: return null,
        owner = responseBlog.owner?.let {
            Owner(
                name = it.name ?: return null,
                avatarUrl = it.avatarUrl
            )
        } ?: return null,
    )
    return SubscribeItem(blog)
}

data class SubscribeItem(
    val blog: Blog
)

@Serializable
data class Blog(
    val title: String,
    val blogUrl: String,
    val owner: Owner,
)

@Serializable
data class Owner(
    val name: String,
    val avatarUrl: String?,
)


@Serializable
private data class SubscribesResponse(
    // val offset: Int? = null,
    // val limit: Int? = null,
    val data: List<Data>? = null,
    // val total: Int? = null
) {

    // @Serializable
    // data class Flags(
    //     val hasTargets: Boolean? = null,
    //     val hasSubscriptionLevels: Boolean? = null,
    //     val showPostDonations: Boolean? = null,
    //     val acceptDonationMessages: Boolean? = null,
    //     val allowGoogleIndex: Boolean? = null,
    //     val allowIndex: Boolean? = null,
    //     val isRssFeedEnabled: Boolean? = null
    // )

    @Serializable
    data class Owner(
        val name: String? = null,
        // val hasAvatar: Boolean? = null,
        val avatarUrl: String? = null,
        // val id: Int? = null
    )

    @Serializable
    data class Blog(
        // val flags: Flags? = null,
        val title: String? = null,
        val owner: Owner? = null,
        val blogUrl: String? = null,
        // val coverUrl: String? = null,
        // val hasAdultContent: Boolean? = null
    )

    @Serializable
    data class Data(
        // val isArchived: Boolean? = null,
// val   price: Double? = null,
        // val customPrice: Double? = null,
        // val nextPayTime: Int? = null,
        // val ownerId: Int? = null,
        // val name: String? = null,
        // val id: Int? = null,
        // val offTime: String? = null,
        // val period: Int? = null,
        val blog: Blog? = null,
        // val levelId: Int? = null,
        // val onTime: Int? = null
    )
}
