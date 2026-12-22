package ru.slartus.boostbuddy.components.post

import androidx.compose.runtime.Stable
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import ru.slartus.boostbuddy.components.BaseComponent
import ru.slartus.boostbuddy.data.Inject
import ru.slartus.boostbuddy.data.repositories.PostLikesStore
import ru.slartus.boostbuddy.data.repositories.PostRepository
import ru.slartus.boostbuddy.data.repositories.SettingsRepository
import ru.slartus.boostbuddy.data.repositories.comments.CommentsRepository
import ru.slartus.boostbuddy.data.repositories.comments.models.Comment
import ru.slartus.boostbuddy.data.repositories.comments.models.Comments
import ru.slartus.boostbuddy.data.repositories.models.Content
import ru.slartus.boostbuddy.data.repositories.models.Poll
import ru.slartus.boostbuddy.data.repositories.models.PollOption
import ru.slartus.boostbuddy.data.repositories.models.Post
import ru.slartus.boostbuddy.data.repositories.models.canComment
import ru.slartus.boostbuddy.navigation.NavigationRouter
import ru.slartus.boostbuddy.navigation.NavigationTree
import ru.slartus.boostbuddy.navigation.navigateTo
import ru.slartus.boostbuddy.utils.messageOrThrow
import ru.slartus.boostbuddy.utils.unauthorizedError

@Stable
interface PostComponent {
    fun onRepeatClicked()
    fun onMoreCommentsClicked()
    fun onMoreRepliesClicked(commentItem: PostViewItem.CommentItem)
    fun onVideoItemClicked(postId: String, postData: Content.OkVideo)
    fun onPollOptionClicked(poll: Poll, pollOption: PollOption)
    fun onVoteClicked(poll: Poll)
    fun onDeleteVoteClicked(poll: Poll)
    fun onLikeClicked()
    fun onCommentTextChanged(text: String)
    fun onReplyClicked(comment: Comment)
    fun onCancelReplyClicked()
    fun onSendCommentClicked()

    val viewStates: Value<PostViewState>
    val onBackClicked: () -> Unit
}

class PostComponentImpl(
    componentContext: ComponentContext,
    private val post: Post,
    scrollToComments: Boolean,
    override val onBackClicked: () -> Unit,
) : BaseComponent<PostViewState, Any>(
    componentContext,
    PostViewState(post, scrollToComments = scrollToComments)
), PostComponent {
    private val settingsRepository by Inject.lazy<SettingsRepository>()
    private val commentsRepository by Inject.lazy<CommentsRepository>()
    private val postRepository by Inject.lazy<PostRepository>()
    private val likesStore by Inject.lazy<PostLikesStore>()
    private val navigationRouter by Inject.lazy<NavigationRouter>()
    private val blogUrl: String = post.user.blogUrl

    /** Sent on this screen, with the comment each one replies to. */
    private val sentComments = mutableListOf<Pair<Comment, Comment?>>()

    init {
        subscribeToken()
        subscribeLikes()
    }

    private fun subscribeLikes() {
        scope.launch {
            likesStore.likes.collect {
                viewState = viewState.copy(post = likesStore.apply(viewState.post))
            }
        }
    }

    private fun subscribeToken() {
        scope.launch {
            settingsRepository.tokenFlow.collect { token ->
                if (token != null)
                    fetchPost()
            }
        }
    }

    private fun fetchPost(offsetId: Int? = null) {
        viewState =
            if (offsetId == null) viewState.copy(progressProgressState = PostViewState.ProgressState.Loading)
            else viewState.copy(items = buildList {
                add(PostViewItem.LoadingMore)
                addAll(viewState.comments)
            }.toImmutableList())
        val sentBefore = sentComments.size
        scope.launch {
            val response = commentsRepository.getComments(
                url = blogUrl,
                postId = post.id,
                offsetId = offsetId
            )
            if (response.isSuccess) {
                val data = response.getOrNull()
                val newItems = buildList {
                    if (data?.hasMore == true)
                        add(PostViewItem.LoadMore)
                    addAll(data?.comments.orEmpty().map { PostViewItem.CommentItem(it) })
                    if (offsetId != null)
                        addAll(viewState.comments)
                }
                    .distinctBy { it.id }
                    // The response may be older than a comment sent while it was loading.
                    .let { items ->
                        sentComments.drop(sentBefore).fold(items) { acc, (comment, replyTo) ->
                            acc.withComment(comment, replyTo)
                        }
                    }
                    .toImmutableList()
                viewState =
                    viewState.copy(
                        items = newItems,
                        progressProgressState = PostViewState.ProgressState.Loaded
                    )
            } else {
                viewState = if (offsetId == null)
                    viewState.copy(
                        progressProgressState = PostViewState.ProgressState.Error(
                            response.exceptionOrNull()?.messageOrThrow() ?: "Ошибка загрузки"
                        )
                    )
                else
                    viewState.copy(items = buildList {
                        add(PostViewItem.ErrorMore)
                        addAll(viewState.comments)
                    }.toImmutableList())
            }
        }
    }

    override fun onRepeatClicked() {
        scope.launch {
            settingsRepository.getAccessToken() ?: unauthorizedError()
            fetchPost()
        }
    }

    override fun onMoreCommentsClicked() {
        scope.launch {
            settingsRepository.getAccessToken() ?: unauthorizedError()
            fetchPost(offsetId = viewState.comments.firstOrNull()?.comment?.intId)
        }
    }

    override fun onMoreRepliesClicked(commentItem: PostViewItem.CommentItem) {
        scope.launch {
            settingsRepository.getAccessToken() ?: unauthorizedError()
            val response = commentsRepository.getComments(
                url = blogUrl,
                postId = post.id,
                offsetId = commentItem.comment.replies.comments.firstOrNull()?.intId,
                parentCommentId = commentItem.comment.intId
            )
            val data = response.getOrNull() ?: return@launch
            val newItems = data.comments
            viewState =
                viewState.copy(
                    items = viewState.comments.map { item ->
                        if (item.comment.id == commentItem.comment.id) {
                            item.copy(
                                comment = item.comment.copy(
                                    replies = Comments(
                                        comments = (newItems + item.comment.replies.comments).distinctBy { it.id },
                                        hasMore = data.hasMore
                                    )
                                )
                            )
                        } else {
                            item
                        }
                    }.toImmutableList()
                )
        }
    }

    override fun onVideoItemClicked(postId: String, postData: Content.OkVideo) {
        navigationRouter.navigateTo(
            NavigationTree.VideoType(
                blogUrl = blogUrl,
                postId = postId,
                postData = postData
            )
        )
    }

    override fun onPollOptionClicked(poll: Poll, pollOption: PollOption) {
        scope.launch {
            if (poll.isMultiple) {
                val newPoll = if (pollOption.id in poll.checked)
                    poll.copy(checked = poll.checked - pollOption.id)
                else
                    poll.copy(checked = poll.checked + pollOption.id)
                replacePoll(newPoll)
            } else {
                if (pollOption.id in poll.answer)
                    postRepository.deletePollVote(poll.id)
                else
                    postRepository.pollVote(poll.id, listOf(pollOption.id))

                val pollResponse = postRepository.getPoll(blogUrl, poll.id)
                if (pollResponse.isSuccess) {
                    val updatedPoll = pollResponse.getOrThrow()
                    replacePoll(updatedPoll)
                }
            }
        }
    }

    private suspend fun refreshPoll(pollId: Int) {
        val pollResponse = postRepository.getPoll(blogUrl, pollId)
        if (pollResponse.isSuccess) {
            val updatedPoll = pollResponse.getOrThrow()
            replacePoll(updatedPoll)
        }
    }

    override fun onVoteClicked(poll: Poll) {
        scope.launch {
            postRepository.pollVote(poll.id, poll.checked.toList())

            refreshPoll(poll.id)
        }
    }

    override fun onDeleteVoteClicked(poll: Poll) {
        scope.launch {
            postRepository.deletePollVote(poll.id)

            refreshPoll(poll.id)
        }
    }

    override fun onLikeClicked() {
        likesStore.toggle(viewState.post)
    }

    override fun onCommentTextChanged(text: String) {
        updateForm { if (it.isSending) it else it.copy(text = text, error = null) }
    }

    override fun onReplyClicked(comment: Comment) {
        updateForm { if (it.isSending) it else it.copy(replyTo = comment, error = null) }
    }

    override fun onCancelReplyClicked() {
        updateForm { if (it.isSending) it else it.copy(replyTo = null) }
    }

    override fun onSendCommentClicked() {
        val form = viewState.commentForm
        if (!form.canSend || !viewState.post.canComment) return
        updateForm { it.copy(isSending = true, error = null) }
        scope.launch {
            commentsRepository.createComment(
                url = blogUrl,
                postId = post.id,
                text = form.text,
                replyTo = form.replyTo?.intId,
            ).onSuccess { comment ->
                addComment(comment, form.replyTo)
            }.onFailure { error ->
                // The text is kept, so nothing typed is lost.
                updateForm { it.copy(isSending = false) }
                val message = error.messageOrThrow()
                updateForm { it.copy(error = "Не удалось отправить: $message") }
            }
        }
    }

    private fun addComment(comment: Comment, replyTo: Comment?) {
        sentComments += comment to replyTo
        val count = viewState.post.count
        viewState = viewState.copy(
            post = viewState.post.copy(count = count.copy(comments = count.comments + 1)),
            items = viewState.items.withComment(comment, replyTo).toImmutableList(),
            commentForm = CommentForm(
                lastSentId = if (replyTo == null) comment.id else viewState.commentForm.lastSentId
            ),
        )
    }

    private fun updateForm(transform: (CommentForm) -> CommentForm) {
        viewState = viewState.copy(commentForm = transform(viewState.commentForm))
    }

    private fun replacePoll(newPoll: Poll) {
        viewState = viewState.copy(
            post = viewState.post.copy(poll = newPoll)
        )
    }
}

/**
 * The list is oldest first, so a new comment goes last; a reply goes last in its thread.
 * A comment that is already there (a reload may have brought it) is not added again.
 */
internal fun List<PostViewItem>.withComment(comment: Comment, replyTo: Comment?): List<PostViewItem> =
    if (replyTo == null) {
        if (any { it.id == comment.id }) this else this + PostViewItem.CommentItem(comment)
    } else map { item ->
        if (item !is PostViewItem.CommentItem || item.comment.id != replyTo.id) return@map item
        val replies = item.comment.replies
        if (replies.comments.any { it.id == comment.id }) return@map item
        item.copy(comment = item.comment.copy(replies = replies.copy(comments = replies.comments + comment)))
    }
