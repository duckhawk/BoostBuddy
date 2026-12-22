package ru.slartus.boostbuddy.notifications

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ru.slartus.boostbuddy.AppActivity
import ru.slartus.boostbuddy.R
import ru.slartus.boostbuddy.data.repositories.Blog
import ru.slartus.boostbuddy.data.repositories.Owner
import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.playback.appPendingIntent

internal object NewPostsNotifications {
    private const val CHANNEL_ID = "new_posts"
    private const val GROUP = "new_posts"
    private const val SUMMARY_TAG = "new_posts_summary"
    private const val NOTIFICATION_ID = 1003
    private const val ACTION_OPEN_BLOG = "ru.slartus.boostbuddy.OPEN_BLOG"
    private const val EXTRA_BLOG_URL = "blog_url"
    private const val EXTRA_AUTHOR = "author"
    private const val EXTRA_AVATAR = "avatar"

    // areNotificationsEnabled() covers POST_NOTIFICATIONS.
    @SuppressLint("MissingPermission")
    fun show(context: Context, posts: List<Post>) {
        val manager = NotificationManagerCompat.from(context)
        if (posts.isEmpty() || !manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Новые посты")
                .build()
        )
        posts.forEach { post ->
            // The post id is the tag, so posts never replace each other's notifications.
            manager.notify(
                post.id,
                NOTIFICATION_ID,
                builder(context)
                    .setContentTitle(post.user.name)
                    .setContentText(post.title.ifBlank { "Новый пост" })
                    .setWhen(post.publishedAt * 1000)
                    .setShowWhen(true)
                    .setContentIntent(openBlogIntent(context, post))
                    .build()
            )
        }
        // Always posted: earlier checks may have left notifications of the same group.
        manager.notify(
            SUMMARY_TAG,
            NOTIFICATION_ID,
            builder(context)
                .setContentTitle("Новые посты")
                .setGroupSummary(true)
                .setContentIntent(context.appPendingIntent())
                .build()
        )
    }

    /** The blog from a notification tap, or null for any other intent. */
    fun blogFrom(intent: Intent): Blog? {
        if (intent.action != ACTION_OPEN_BLOG) return null
        return Blog(
            title = "",
            blogUrl = intent.getStringExtra(EXTRA_BLOG_URL)?.takeIf { it.isNotBlank() } ?: return null,
            owner = Owner(
                name = intent.getStringExtra(EXTRA_AUTHOR).orEmpty(),
                avatarUrl = intent.getStringExtra(EXTRA_AVATAR),
            )
        )
    }

    private fun builder(context: Context) =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setGroup(GROUP)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)

    private fun openBlogIntent(context: Context, post: Post): PendingIntent =
        PendingIntent.getActivity(
            context,
            post.id.hashCode(),
            Intent(context, AppActivity::class.java)
                .setAction(ACTION_OPEN_BLOG)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_BLOG_URL, post.user.blogUrl)
                .putExtra(EXTRA_AUTHOR, post.user.name)
                .putExtra(EXTRA_AVATAR, post.user.avatarUrl),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}
