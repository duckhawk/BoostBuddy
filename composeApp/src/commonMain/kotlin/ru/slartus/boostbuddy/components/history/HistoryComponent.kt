package ru.slartus.boostbuddy.components.history

import androidx.compose.runtime.Stable
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import ru.slartus.boostbuddy.components.BaseComponent
import ru.slartus.boostbuddy.data.Inject
import ru.slartus.boostbuddy.data.repositories.PostRepository
import ru.slartus.boostbuddy.data.repositories.WatchHistoryItem
import ru.slartus.boostbuddy.data.repositories.WatchHistoryRepository
import ru.slartus.boostbuddy.data.repositories.models.Content
import ru.slartus.boostbuddy.navigation.NavigationRouter
import ru.slartus.boostbuddy.navigation.NavigationTree
import ru.slartus.boostbuddy.navigation.navigateTo
import ru.slartus.boostbuddy.utils.messageOrThrow

@Stable
interface HistoryComponent {
    val viewStates: Value<HistoryViewState>
    fun onBackClicked()
    fun onClearClicked()
    fun onItemClicked(item: WatchHistoryItem)
    fun onRemoveClicked(videoId: String)
}

data class HistoryViewState(
    val items: List<WatchHistoryItem> = emptyList(),
    val loadingVideoId: String? = null,
    val error: String? = null,
)

internal class HistoryComponentImpl(
    componentContext: ComponentContext,
    private val onBack: () -> Unit,
) : BaseComponent<HistoryViewState, Any>(componentContext, HistoryViewState()),
    HistoryComponent {
    private val repository by Inject.lazy<WatchHistoryRepository>()
    private val postRepository by Inject.lazy<PostRepository>()
    private val navigationRouter by Inject.lazy<NavigationRouter>()

    init {
        scope.launch {
            repository.items.collect { viewState = viewState.copy(items = it) }
        }
    }

    override fun onBackClicked() = onBack()

    override fun onClearClicked() {
        viewState = viewState.copy(error = null)
        repository.clear()
    }

    override fun onRemoveClicked(videoId: String) {
        viewState = viewState.copy(error = null)
        repository.remove(videoId)
    }

    override fun onItemClicked(item: WatchHistoryItem) {
        if (viewState.loadingVideoId != null) return
        viewState = viewState.copy(loadingVideoId = item.videoId, error = null)
        scope.launch {
            val result = postRepository.getPost(item.blogUrl, item.postId)
            ensureActive()
            val video = result.getOrNull()?.data
                ?.filterIsInstance<Content.OkVideo>()
                ?.find { it.id == item.videoId }
            if (video == null) {
                viewState = viewState.copy(
                    loadingVideoId = null,
                    error = result.exceptionOrNull()?.messageOrThrow()
                        ?: "Видео больше недоступно",
                )
            } else {
                viewState = viewState.copy(loadingVideoId = null)
                navigationRouter.navigateTo(
                    NavigationTree.VideoType(item.blogUrl, item.postId, video)
                )
            }
        }
    }
}
