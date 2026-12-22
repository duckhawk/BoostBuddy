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
import java.util.concurrent.TimeUnit

/**
 * Checks the feed for new posts. Boosty's push needs its own Firebase keys, so a third-party
 * client can only poll; the notifications endpoint does not report new posts.
 */
internal class NewPostsWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = Inject.instance<SettingsRepository>()
        if (!settings.getSettings().notifyNewPosts || settings.getAccessToken().isNullOrEmpty()) {
            return Result.success()
        }
        val posts = Inject.instance<FeedRepository>().getData(offset = null, filter = Filter())
            .getOrElse { return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success() }
            .items
        // Logged out or turned off while the request was in flight.
        if (!settings.getSettings().notifyNewPosts || settings.getAccessToken().isNullOrEmpty()) {
            return Result.success()
        }
        val tracker = Inject.instance<NewPostsTracker>()
        val newPosts = tracker.findNew(posts).filter { it.hasAccess }
        tracker.markSeen(posts)
        NewPostsNotifications.show(applicationContext, newPosts)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "new_posts"
        private const val PERIOD_MINUTES = 30L
        private const val MAX_ATTEMPTS = 2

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
