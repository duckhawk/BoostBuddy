package ru.slartus.boostbuddy.data.repositories

import kotlinx.serialization.json.Json
import ru.slartus.boostbuddy.data.api.model.RemoteBlogInfoResponse
import ru.slartus.boostbuddy.data.api.model.RemoteSubscriptionLevelsResponse
import ru.slartus.boostbuddy.utils.formatThousands
import ru.slartus.boostbuddy.utils.pluralRu
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlogProfileMappingTest {
    private val json = Json { ignoreUnknownKeys = true }

    // Shapes as returned by api.boosty.to (trimmed).
    private val levels = json.decodeFromString<RemoteSubscriptionLevelsResponse>(
        """
        {"currentId": 664496, "data": [
            {"id": 663957, "name": "Follower", "price": 0, "isArchived": false, "deleted": false},
            {"id": 664499, "name": "1000", "price": 1000, "isArchived": false, "deleted": false},
            {"id": 664496, "name": "100", "price": 100, "isArchived": false, "deleted": false},
            {"id": 1, "name": "Old", "price": 50, "isArchived": true, "deleted": false},
            {"id": 2, "name": "Hidden", "price": 70, "isHidden": true}
        ]}
        """.trimIndent()
    )

    private fun info(extra: String) = json.decodeFromString<RemoteBlogInfoResponse>(
        """{"blogUrl": "author", "title": "", "owner": {"name": "Автор"},
            "count": {"posts": 163, "subscribers": 1102}$extra}"""
    )

    @Test
    fun paidSubscriptionShowsTheLevelAndAllowsNoInAppActions() {
        val profile = mapBlogProfile(
            info(""","isSubscribed": true, "subscriptionKind": "paid", "subscription": {"levelId": 664496}"""),
            levels,
        )
        assertEquals(BlogSubscription.Kind.Paid, profile.subscription.kind)
        assertEquals("100", profile.subscription.levelName)
        assertFalse(profile.canFollow)
        assertEquals(1102, profile.subscribersCount)
        assertEquals(163, profile.postsCount)
    }

    @Test
    fun freeSubscriptionIsRecognised() {
        val profile = mapBlogProfile(
            info(""","isSubscribed": true, "subscriptionKind": "free", "subscription": {"levelId": 663957}"""),
            levels,
        )
        assertEquals(BlogSubscription.Kind.Free, profile.subscription.kind)
        assertEquals("Follower", profile.subscription.levelName)
        assertFalse(profile.canFollow)
    }

    @Test
    fun noSubscriptionWithAFreeLevelCanFollow() {
        val profile = mapBlogProfile(info(""","isSubscribed": false, "subscriptionKind": "none""""), levels)
        assertEquals(BlogSubscription.Kind.None, profile.subscription.kind)
        assertTrue(profile.canFollow)
        // currentId of the levels response must not be shown as "your level" without a subscription.
        assertNull(profile.subscription.levelName)
    }

    @Test
    fun noFreeLevelMeansNoFollow() {
        val paidOnly = RemoteSubscriptionLevelsResponse(data = levels.data!!.filter { it.price != 0 })
        val profile = mapBlogProfile(info(""","subscriptionKind": "none""""), paidOnly)
        assertFalse(profile.canFollow)
        assertNull(mapBlogProfile(info(""","subscriptionKind": "none""""), null).freeLevel)
    }

    @Test
    fun unknownSubscriptionKindAllowsNothing() {
        val profile = mapBlogProfile(info(""","isSubscribed": true, "subscriptionKind": "gift""""), levels)
        assertEquals(BlogSubscription.Kind.Unknown, profile.subscription.kind)
        assertFalse(profile.canFollow)
        val missing = mapBlogProfile(info(""","isSubscribed": true"""), levels)
        assertEquals(BlogSubscription.Kind.Unknown, missing.subscription.kind)
        assertFalse(missing.canFollow)
    }

    @Test
    fun paidLevelsAreAvailableOnesCheapestFirst() {
        val profile = mapBlogProfile(info(""","subscriptionKind": "none""""), levels)
        assertEquals(listOf("100", "1000"), profile.paidLevels.map { it.name })
        assertEquals("Follower", profile.freeLevel?.name)
    }

    @Test
    fun russianPlural() {
        val forms = listOf(1, 2, 5, 11, 12, 21, 22, 25, 111, 1102).map {
            pluralRu(it, "подписчик", "подписчика", "подписчиков")
        }
        assertEquals(
            listOf(
                "подписчик", "подписчика", "подписчиков", "подписчиков", "подписчиков",
                "подписчик", "подписчика", "подписчиков", "подписчиков", "подписчика",
            ),
            forms,
        )
    }

    @Test
    fun thousandsAreGrouped() {
        assertEquals("1\u00A0220\u00A0179", formatThousands(1_220_179))
        assertEquals("100", formatThousands(100))
        assertEquals("0", formatThousands(0))
    }
}
