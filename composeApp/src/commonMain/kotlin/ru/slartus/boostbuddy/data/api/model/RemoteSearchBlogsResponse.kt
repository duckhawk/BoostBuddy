package ru.slartus.boostbuddy.data.api.model

import kotlinx.serialization.Serializable

@Serializable
internal class RemoteSearchBlogsResponse(
    val data: Data? = null,
    val extra: RemotePostResponse.Extra? = null,
) {
    @Serializable
    class Data(
        val searchBlogs: List<SearchBlog>? = null,
    )

    @Serializable
    class SearchBlog(
        val blog: Blog? = null,
    )

    @Serializable
    class Blog(
        val title: String? = null,
        val blogUrl: String? = null,
        val owner: Owner? = null,
    )

    @Serializable
    class Owner(
        val name: String? = null,
        val avatarUrl: String? = null,
    )
}
