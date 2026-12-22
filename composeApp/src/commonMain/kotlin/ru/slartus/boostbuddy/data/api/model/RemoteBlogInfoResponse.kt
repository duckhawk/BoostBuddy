package ru.slartus.boostbuddy.data.api.model

import kotlinx.serialization.Serializable
import ru.slartus.boostbuddy.data.repositories.models.ContentResponse

@Serializable
internal data class RemoteBlogInfoResponse(
    val title: String? = null,
    val blogUrl: String? = null,
    val owner: Owner? = null,
    val signedQuery: String? = null,
    val description: List<ContentResponse>? = null,
    val count: Count? = null,
    val isSubscribed: Boolean? = null,
    /** "none", "free" (follow) or "paid". */
    val subscriptionKind: String? = null,
    val subscription: Subscription? = null,
) {
    @Serializable
    data class Owner(
        val name: String? = null,
        val avatarUrl: String? = null
    )

    @Serializable
    data class Count(
        val posts: Int? = null,
        val subscribers: Int? = null,
    )

    @Serializable
    data class Subscription(
        val levelId: Long? = null,
    )
}

@Serializable
internal data class RemoteSubscriptionLevelsResponse(
    val data: List<Level>? = null,
    val currentId: Long? = null,
) {
    @Serializable
    data class Level(
        val id: Long? = null,
        val name: String? = null,
        /** Monthly price in the blog currency (RUB for the levels seen so far). */
        val price: Int? = null,
        val isArchived: Boolean? = null,
        val deleted: Boolean? = null,
        val isHidden: Boolean? = null,
    )
}
