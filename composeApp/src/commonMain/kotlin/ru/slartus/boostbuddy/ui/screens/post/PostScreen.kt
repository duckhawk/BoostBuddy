package ru.slartus.boostbuddy.ui.screens.post

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.seiko.imageloader.rememberImagePainter
import kotlinx.collections.immutable.ImmutableList
import ru.slartus.boostbuddy.components.post.CommentForm
import ru.slartus.boostbuddy.components.post.PostComponent
import ru.slartus.boostbuddy.components.post.PostViewItem
import ru.slartus.boostbuddy.components.post.PostViewState
import ru.slartus.boostbuddy.data.repositories.comments.models.Comment
import ru.slartus.boostbuddy.data.repositories.models.Content
import ru.slartus.boostbuddy.data.repositories.models.Poll
import ru.slartus.boostbuddy.data.repositories.models.PollOption
import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.data.repositories.models.canComment
import ru.slartus.boostbuddy.ui.common.HorizontalSpacer
import ru.slartus.boostbuddy.ui.common.LocalPlatformConfiguration
import ru.slartus.boostbuddy.ui.common.VerticalSpacer
import ru.slartus.boostbuddy.ui.screens.PostView
import ru.slartus.boostbuddy.ui.screens.blog.ContentView
import ru.slartus.boostbuddy.ui.screens.blog.FocusableBox
import ru.slartus.boostbuddy.ui.widgets.ErrorView
import ru.slartus.boostbuddy.ui.widgets.LoaderView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PostScreen(component: PostComponent) {
    val state by component.viewStates.subscribeAsState()
    // Typing with a TV remote is not practical, and the field would catch the D-pad focus.
    val canComment = state.post.canComment && LocalPlatformConfiguration.current.platform.isPhone

    Scaffold(
        bottomBar = {
            if (canComment && state.progressProgressState is PostViewState.ProgressState.Loaded) {
                CommentFormView(
                    form = state.commentForm,
                    onTextChange = component::onCommentTextChanged,
                    onCancelReplyClick = component::onCancelReplyClicked,
                    onSendClick = component::onSendCommentClicked,
                )
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(state.post.title) },
                navigationIcon = {
                    IconButton(onClick = {
                        component.onBackClicked()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад"
                        )
                    }
                }
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            when (val progressState = state.progressProgressState) {
                is PostViewState.ProgressState.Error -> ErrorView(
                    message = progressState.description,
                    onRepeatClick = {
                        component.onRepeatClicked()
                    }
                )

                PostViewState.ProgressState.Init,
                PostViewState.ProgressState.Loading -> LoaderView()

                is PostViewState.ProgressState.Loaded ->
                    FullPostView(
                        post = state.post,
                        items = state.items,
                        scrollToComments = state.scrollToComments,
                        lastSentCommentId = state.commentForm.lastSentId,
                        onReplyClick = if (canComment) component::onReplyClicked else null,
                        onMoreClick = {
                            component.onMoreCommentsClicked()
                        },
                        onMoreRepliesClick = {
                            component.onMoreRepliesClicked(it)
                        },
                        onVideoClick = {
                            component.onVideoItemClicked(state.post.id, it)
                        },
                        onPollOptionClick = { _, poll, option ->
                            component.onPollOptionClicked(poll, option)
                        },
                        onVoteClick = { _, poll -> component.onVoteClicked(poll) },
                        onDeleteVoteClick = { _, poll -> component.onDeleteVoteClicked(poll) },
                        onLikeClick = { component.onLikeClicked() },
                    )
            }
        }
    }
}

@Composable
private fun FullPostView(
    post: Post,
    items: ImmutableList<PostViewItem>,
    scrollToComments: Boolean,
    lastSentCommentId: String?,
    onReplyClick: ((Comment) -> Unit)?,
    onMoreClick: () -> Unit,
    onMoreRepliesClick: (PostViewItem.CommentItem) -> Unit,
    onVideoClick: (okVideoData: Content.OkVideo) -> Unit,
    onPollOptionClick: (Post, Poll, PollOption) -> Unit,
    onVoteClick: (Post, poll: Poll) -> Unit,
    onDeleteVoteClick: (Post, poll: Poll) -> Unit,
    onLikeClick: () -> Unit,
) {
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = if (scrollToComments && items.isNotEmpty()) 1 else 0
    )
    var shownSentCommentId by rememberSaveable { mutableStateOf(lastSentCommentId) }
    LaunchedEffect(lastSentCommentId) {
        if (lastSentCommentId == null || lastSentCommentId == shownSentCommentId) return@LaunchedEffect
        shownSentCommentId = lastSentCommentId
        val index = items.indexOfLast { it.id == lastSentCommentId }
        // The post itself is item 0.
        if (index >= 0) state.animateScrollToItem(index + 1)
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), state = state) {
        item(contentType = "post", key = "post_${post.id}") {
            PostView(
                post = post,
                showBlogInfo = false,
                onVideoClick = onVideoClick,
                onCommentsClick = {},
                onLikeClick = onLikeClick,
                onPollOptionClick = onPollOptionClick,
                onVoteClick = onVoteClick,
                onDeleteVoteClick = onDeleteVoteClick,
                onBlogClick = {}
            )
        }
        if (items.isEmpty()) {
            item(contentType = "empty", key = "empty_comments") { EmptyCommentsView() }
        }
        commentsView(items, onReplyClick, onMoreClick, onMoreRepliesClick)
    }
}

@Composable
private fun EmptyCommentsView() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Комментариев пока нет",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

private fun LazyListScope.commentsView(
    items: ImmutableList<PostViewItem>,
    onReplyClick: ((Comment) -> Unit)?,
    onMoreClick: () -> Unit,
    onMoreRepliesClick: (PostViewItem.CommentItem) -> Unit
) {
    items(
        items = items,
        key = { it.id },
        contentType = {
            when (it) {
                is PostViewItem.CommentItem -> "CommentItem"
                PostViewItem.ErrorMore -> "ErrorMore"
                PostViewItem.LoadMore -> "LoadMore"
                PostViewItem.LoadingMore -> "LoadingMore"
            }
        }
    ) { commentItem ->
        when (commentItem) {
            is PostViewItem.CommentItem -> {
                CommentView(
                    commentItem.comment,
                    onReplyClick = onReplyClick?.let { { it(commentItem.comment) } },
                    onMoreRepliesClick = { onMoreRepliesClick(commentItem) })
                VerticalSpacer(8.dp)
            }

            PostViewItem.ErrorMore -> FocusableBox(Modifier.fillMaxWidth()) {
                Box(Modifier.clickable { onMoreClick() }.padding(8.dp)) {
                    Text(
                        text = "Ошибка загрузки. Нажми для повтора",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            PostViewItem.LoadMore -> FocusableBox(Modifier.fillMaxWidth()) {
                Box(Modifier.clickable { onMoreClick() }.padding(8.dp)) {
                    Text(
                        text = "Показать ещё комментарии",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            PostViewItem.LoadingMore -> FocusableBox(Modifier.fillMaxWidth()) {
                Box(Modifier.padding(8.dp)) {
                    Text(
                        text = "Загрузка",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentView(
    comment: Comment,
    isReply: Boolean = false,
    onReplyClick: (() -> Unit)? = null,
    onMoreRepliesClick: () -> Unit
) {
    Row(
        Modifier
            .background(MaterialTheme.colorScheme.onPrimary)
            .padding(8.dp)
    ) {
        if (!comment.author.avatarUrl.isNullOrEmpty()) {
            Image(
                modifier = Modifier
                    .size(if (isReply) 36.dp else 48.dp)
                    .clip(CircleShape),
                painter = rememberImagePainter(comment.author.avatarUrl),
                contentDescription = "avatar",
                contentScale = ContentScale.Fit
            )
        } else {
            Icon(
                modifier = Modifier
                    .size(if (isReply) 36.dp else 48.dp)
                    .clip(CircleShape),
                imageVector = Icons.Default.Person,
                tint = MaterialTheme.colorScheme.primary,
                contentDescription = "empty avatar"
            )
        }
        HorizontalSpacer(8.dp)
        Column {
            Text(
                modifier = Modifier.fillMaxWidth(),
                text = comment.author.name,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium
            )
            VerticalSpacer(4.dp)
            comment.content.forEach { postData ->
                ContentView("", postData, {})
            }

            Text(
                modifier = Modifier.fillMaxWidth(),
                text = comment.createdAtText,
                style = MaterialTheme.typography.bodySmall
            )
            // Only for top-level comments: that is what the API is known to accept.
            onReplyClick?.let {
                TextButton(
                    modifier = Modifier.testTag(PostScreenTestTags.REPLY),
                    onClick = it,
                ) { Text("Ответить") }
            }

            if (comment.replies.hasMore) {
                FocusableBox(Modifier.fillMaxWidth()) {
                    Box(Modifier.clickable { onMoreRepliesClick() }.padding(8.dp)) {
                        Text(
                            text = "ещё ответы",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
            comment.replies.comments.forEach { reply ->
                CommentView(reply, isReply = true, onMoreRepliesClick = {})
            }
        }
    }
}

internal object PostScreenTestTags {
    const val REPLY = "post_comment_reply"
    const val COMMENT_FIELD = "post_comment_field"
    const val COMMENT_SEND = "post_comment_send"
}

@Composable
private fun CommentFormView(
    form: CommentForm,
    onTextChange: (String) -> Unit,
    onCancelReplyClick: () -> Unit,
    onSendClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        form.replyTo?.let { comment ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = "Ответ: ${comment.author.name}",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onCancelReplyClick, enabled = !form.isSending) {
                    Icon(Icons.Default.Close, contentDescription = "Отменить ответ")
                }
            }
        }
        form.error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                modifier = Modifier.weight(1f).testTag(PostScreenTestTags.COMMENT_FIELD),
                value = form.text,
                onValueChange = onTextChange,
                enabled = !form.isSending,
                placeholder = { Text("Комментарий") },
                maxLines = 5,
            )
            if (form.isSending) {
                CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp))
            } else {
                IconButton(
                    modifier = Modifier.testTag(PostScreenTestTags.COMMENT_SEND),
                    onClick = onSendClick,
                    enabled = form.canSend,
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить")
                }
            }
        }
    }
}
