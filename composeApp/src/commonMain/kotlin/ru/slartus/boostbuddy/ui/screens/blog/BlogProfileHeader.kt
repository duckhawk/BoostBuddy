package ru.slartus.boostbuddy.ui.screens.blog

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.seiko.imageloader.rememberImagePainter
import ru.slartus.boostbuddy.data.repositories.Blog
import ru.slartus.boostbuddy.data.repositories.BlogProfile
import ru.slartus.boostbuddy.data.repositories.BlogSubscription
import ru.slartus.boostbuddy.data.repositories.SubscriptionLevel
import ru.slartus.boostbuddy.utils.formatThousands
import ru.slartus.boostbuddy.utils.pluralRu

internal object BlogProfileHeaderTestTags {
    const val FOLLOW = "blog_profile_follow"
    const val UNFOLLOW = "blog_profile_unfollow"
    const val MANAGE = "blog_profile_manage"
    const val DESCRIPTION_TOGGLE = "blog_profile_description_toggle"
    const val LEVELS_TOGGLE = "blog_profile_levels_toggle"
    const val LEVEL = "blog_profile_level"
}

@Composable
internal fun BlogProfileHeader(
    blog: Blog,
    profile: BlogProfile?,
    subscriptionInProgress: Boolean,
    subscriptionError: String?,
    onFollowClick: () -> Unit,
    onUnfollowClick: () -> Unit,
    onManageSubscriptionClick: () -> Unit,
    onLevelClick: (SubscriptionLevel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            blog.owner.avatarUrl?.let { avatarUrl ->
                Image(
                    painter = rememberImagePainter(avatarUrl),
                    contentDescription = "Аватар",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = blog.owner.name, style = MaterialTheme.typography.titleMedium)
                if (blog.title.isNotBlank()) {
                    Text(text = blog.title, style = MaterialTheme.typography.bodyMedium)
                }
                profile?.let {
                    Text(
                        text = countsText(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }

        profile ?: return@Column

        SubscriptionRow(
            profile = profile,
            inProgress = subscriptionInProgress,
            onFollowClick = onFollowClick,
            onUnfollowClick = onUnfollowClick,
            onManageSubscriptionClick = onManageSubscriptionClick,
        )
        subscriptionError?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        if (profile.description.isNotEmpty()) {
            ExpandableSection(
                title = "Об авторе",
                testTag = BlogProfileHeaderTestTags.DESCRIPTION_TOGGLE,
            ) {
                profile.description.forEach { content ->
                    ContentView(profile.signedQuery, content, onVideoClick = {})
                }
            }
        }

        if (profile.paidLevels.isNotEmpty()) {
            ExpandableSection(
                title = "Уровни подписки",
                testTag = BlogProfileHeaderTestTags.LEVELS_TOGGLE,
            ) {
                profile.paidLevels.forEach { level ->
                    FocusFrame(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(BlogProfileHeaderTestTags.LEVEL),
                        onClick = { onLevelClick(level) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = level.name.ifEmpty { "Уровень" },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${formatThousands(level.price)} ₽ в месяц",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                Text(
                    text = "Оформление и оплата — на boosty.to",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun SubscriptionRow(
    profile: BlogProfile,
    inProgress: Boolean,
    onFollowClick: () -> Unit,
    onUnfollowClick: () -> Unit,
    onManageSubscriptionClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (profile.subscription.kind) {
            BlogSubscription.Kind.None -> if (profile.canFollow) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(
                        modifier = Modifier.testTag(BlogProfileHeaderTestTags.FOLLOW),
                        enabled = !inProgress,
                        onClick = onFollowClick,
                    ) { Text("Подписаться бесплатно") }
                    if (inProgress) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }

            BlogSubscription.Kind.Free -> {
                Text("Вы подписаны бесплатно", style = MaterialTheme.typography.bodyMedium)
                TextButton(
                    modifier = Modifier.testTag(BlogProfileHeaderTestTags.UNFOLLOW),
                    onClick = onUnfollowClick,
                ) { Text("Отписаться на boosty.to") }
            }

            BlogSubscription.Kind.Paid -> {
                Text(
                    text = profile.subscription.levelName?.let { "Ваш уровень: $it" } ?: "Платная подписка",
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(
                    modifier = Modifier.testTag(BlogProfileHeaderTestTags.MANAGE),
                    onClick = onManageSubscriptionClick,
                ) { Text("Управлять на boosty.to") }
            }

            BlogSubscription.Kind.Unknown -> Unit
        }
    }
}

@Composable
private fun ExpandableSection(
    title: String,
    testTag: String,
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FocusFrame(
            modifier = Modifier.fillMaxWidth().testTag(testTag),
            onClick = { expanded = !expanded },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                )
            }
        }
        if (expanded) content()
    }
}

/** A single clickable focus target (TV remote) with the app's focus frame. */
@Composable
private fun FocusFrame(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(1.dp, MaterialTheme.colorScheme.error) else Modifier)
            .clickable(onClick = onClick)
    ) {
        content()
    }
}

private fun countsText(profile: BlogProfile): String {
    val subscribers = profile.subscribersCount
    val posts = profile.postsCount
    return "${formatThousands(subscribers)} ${pluralRu(subscribers, "подписчик", "подписчика", "подписчиков")}" +
        " · ${formatThousands(posts)} ${pluralRu(posts, "пост", "поста", "постов")}"
}
