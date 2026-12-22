package ru.slartus.boostbuddy.data.repositories

import ru.slartus.boostbuddy.data.api.model.RemoteBlogInfoResponse
import ru.slartus.boostbuddy.data.api.model.RemoteSubscriptionLevelsResponse
import ru.slartus.boostbuddy.data.repositories.models.Content
import ru.slartus.boostbuddy.data.repositories.models.mapToContent
import ru.slartus.boostbuddy.data.repositories.models.mergeText

data class BlogProfile(
    val description: List<Content>,
    val signedQuery: String,
    val subscribersCount: Int,
    val postsCount: Int,
    val subscription: BlogSubscription,
    /** The free ("Follower") level, if the blog offers one. */
    val freeLevel: SubscriptionLevel?,
    /** Paid levels available to subscribe to, cheapest first. */
    val paidLevels: List<SubscriptionLevel>,
) {
    /**
     * Free subscription is offered only when the user has no subscription at all. Ending a
     * subscription is never done in the app: the API's unsubscribe also ends a paid one.
     */
    val canFollow: Boolean get() = subscription.kind == BlogSubscription.Kind.None && freeLevel != null
}

data class BlogSubscription(
    val kind: Kind,
    val levelName: String?,
) {
    enum class Kind { None, Free, Paid, Unknown }
}

data class SubscriptionLevel(
    val id: Long,
    val name: String,
    /** Monthly price in rubles. */
    val price: Int,
)

private class ParsedLevel(val level: SubscriptionLevel, val isAvailable: Boolean)

internal fun mapBlogProfile(
    info: RemoteBlogInfoResponse,
    levels: RemoteSubscriptionLevelsResponse?,
): BlogProfile {
    val allLevels = levels?.data.orEmpty().mapNotNull { level ->
        ParsedLevel(
            level = SubscriptionLevel(
                id = level.id ?: return@mapNotNull null,
                name = level.name?.trim().orEmpty(),
                price = level.price ?: return@mapNotNull null,
            ),
            isAvailable = level.isArchived != true && level.deleted != true && level.isHidden != true,
        )
    }
    val available = allLevels.filter { it.isAvailable }.map { it.level }
    val currentLevelId = info.subscription?.levelId ?: levels?.currentId
    val kind = when (info.subscriptionKind) {
        "none" -> BlogSubscription.Kind.None
        "free" -> BlogSubscription.Kind.Free
        "paid" -> BlogSubscription.Kind.Paid
        null -> if (info.isSubscribed == false) BlogSubscription.Kind.None else BlogSubscription.Kind.Unknown
        else -> BlogSubscription.Kind.Unknown
    }
    return BlogProfile(
        description = info.description?.map { it.mapToContent() }.orEmpty().mergeText(),
        signedQuery = info.signedQuery.orEmpty(),
        subscribersCount = info.count?.subscribers ?: 0,
        postsCount = info.count?.posts ?: 0,
        subscription = BlogSubscription(
            kind = kind,
            levelName = currentLevelId
                ?.let { id -> allLevels.firstOrNull { it.level.id == id }?.level?.name }
                ?.takeIf { it.isNotEmpty() && kind != BlogSubscription.Kind.None },
        ),
        freeLevel = available.firstOrNull { it.price == 0 },
        paidLevels = available.filter { it.price > 0 }.sortedBy { it.price },
    )
}
