package ru.slartus.boostbuddy.components.bookmarks

import androidx.compose.runtime.Stable
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import ru.slartus.boostbuddy.components.BaseComponent
import ru.slartus.boostbuddy.data.Inject
import ru.slartus.boostbuddy.data.repositories.Bookmark
import ru.slartus.boostbuddy.data.repositories.BookmarksRepository
import ru.slartus.boostbuddy.data.repositories.PostRepository
import ru.slartus.boostbuddy.navigation.NavigationRouter
import ru.slartus.boostbuddy.navigation.NavigationTree
import ru.slartus.boostbuddy.navigation.navigateTo
import ru.slartus.boostbuddy.utils.messageOrThrow

@Stable
interface BookmarksComponent {
    val viewStates: Value<BookmarksViewState>
    fun onBackClicked()
    fun onItemClicked(item: Bookmark)
    fun onRemoveClicked(postId: String)
}

data class BookmarksViewState(
    val items: List<Bookmark> = emptyList(),
    val loadingPostId: String? = null,
    val error: String? = null,
)

internal class BookmarksComponentImpl(
    componentContext: ComponentContext,
    private val onBack: () -> Unit,
) : BaseComponent<BookmarksViewState, Any>(componentContext, BookmarksViewState()),
    BookmarksComponent {
    private val repository by Inject.lazy<BookmarksRepository>()
    private val postRepository by Inject.lazy<PostRepository>()
    private val navigationRouter by Inject.lazy<NavigationRouter>()

    init {
        scope.launch {
            repository.items.collect { viewState = viewState.copy(items = it) }
        }
    }

    override fun onBackClicked() = onBack()

    override fun onRemoveClicked(postId: String) {
        viewState = viewState.copy(error = null)
        repository.remove(postId)
    }

    /** The post is loaded anew: its media links expire. */
    override fun onItemClicked(item: Bookmark) {
        if (viewState.loadingPostId != null) return
        viewState = viewState.copy(loadingPostId = item.postId, error = null)
        scope.launch {
            val result = postRepository.getPost(item.blogUrl, item.postId)
            ensureActive()
            viewState = viewState.copy(loadingPostId = null)
            result
                .onSuccess {
                    navigationRouter.navigateTo(NavigationTree.BlogPost(it, scrollToComments = false))
                }
                .onFailure { viewState = viewState.copy(error = it.messageOrThrow()) }
        }
    }
}
