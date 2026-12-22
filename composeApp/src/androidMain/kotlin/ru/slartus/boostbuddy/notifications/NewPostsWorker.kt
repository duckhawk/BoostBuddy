package ru.slartus.boostbuddy.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ru.slartus.boostbuddy.components.filter.Filter
import ru.slartus.boostbuddy.data.Inject
import ru.slartus.boostbuddy.data.repositories.FeedRepository
import ru.slartus.boostbuddy.data.repositories.NewPostsTracker
import ru.slartus.boostbuddy.data.repositories.SettingsRepository
import ru.slartus.boostbuddy.data.repositories.models.Post
import java.util.concurrent.TimeUnit

/**
 * Checks the feed for new posts. Boosty's push needs its own Firebase keys, so a third-party
 * client can only poll; the notifications endpoint does not report new posts.
 */
internal class NewPostsWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    // Not Inject.lazy, which reads the DI right away: WorkManager may create the worker before Application.onCreate has set up the DI.
    private val settings by lazy { Inject.instance<SettingsRepository>() }
    private val tracker by lazy { Inject.instance<NewPostsTracker>() }
    private val feed by lazy { Inject.instance<FeedRepository>() }

    override suspend fun doWork(): Result {
        if (!isActive()) return Result.success()
        val now = System.currentTimeMillis() / 1000
        val since = tracker.since()
        if (since == null) {
            tracker.start(now)
            return Result.success()
        }

        val feedPosts = loadPostsSince(since)
        // Logged out or turned off while the requests were in flight.
        if (!isActive()) return Result.success()
        NewPostsNotifications.show(applicationContext, tracker.claimNew(feedPosts.posts).filter { it.hasAccess })
        if (!feedPosts.isComplete) {
            // What was not reached stays new: the tracking start is not moved.
            return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
        }
        // The newest post is a lower bound of the server time, whatever the device clock says.
        feedPosts.posts.maxOfOrNull { it.publishedAt }?.let { tracker.advance(minOf(now, it) - KEEP_SECONDS) }
        return Result.success()
    }

    private class FeedPosts(val posts: List<Post>, val isComplete: Boolean)

    private suspend fun isActive(): Boolean =
        settings.getSettings().notifyNewPosts &&
            !settings.getAccessToken().isNullOrEmpty() &&
            !settings.hasPendingSession()

    /** The feed is newest first: stops at the first page without posts from [since] on. */
    private suspend fun loadPostsSince(since: Long): FeedPosts {
        val result = mutableListOf<Post>()
        var offset: String? = null
        repeat(MAX_PAGES) {
            val page = feed.getData(offset = offset, filter = Filter()).getOrNull()
                ?: return FeedPosts(result, isComplete = false)
            val recent = page.items.filter { it.publishedAt >= since }
            result += recent
            val extra = page.extra
            if (recent.isEmpty() || extra == null || extra.isLast) return FeedPosts(result, isComplete = true)
            offset = extra.offset
        }
        return FeedPosts(result, isComplete = true)
    }

    companion object {
        private const val WORK_NAME = "new_posts"
        private const val PERIOD_MINUTES = 30L
        private const val MAX_ATTEMPTS = 2
        private const val MAX_PAGES = 30

        /** Posts may show up in the feed later than their publish time. */
        private const val KEEP_SECONDS = 2 * 24 * 60 * 60L

        fun setEnabled(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<NewPostsWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
