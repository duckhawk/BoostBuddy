package ru.slartus.boostbuddy.components.subscribes

import androidx.compose.runtime.Stable
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import ru.slartus.boostbuddy.components.BaseComponent
import ru.slartus.boostbuddy.data.Inject
import ru.slartus.boostbuddy.data.repositories.Blog
import ru.slartus.boostbuddy.data.repositories.ProfileRepository
import ru.slartus.boostbuddy.data.repositories.SettingsRepository
import ru.slartus.boostbuddy.data.repositories.SubscribeItem
import ru.slartus.boostbuddy.data.repositories.SubscribesRepository
import ru.slartus.boostbuddy.navigation.NavigationRouter
import ru.slartus.boostbuddy.navigation.NavigationTree
import ru.slartus.boostbuddy.navigation.navigateTo
import ru.slartus.boostbuddy.utils.messageOrThrow
import ru.slartus.boostbuddy.utils.unauthorizedError

@Stable
interface SubscribesComponent {
    val viewStates: Value<SubscribesViewState>
    fun onItemClicked(item: SubscribeItem)
    fun onMyBlogClicked(blog: Blog)
    fun onRepeatClicked()
    fun refresh()
    fun onSearchQueryChange(query: String)
    fun onSearchResultClicked(blog: Blog)
    fun onSearchRepeatClicked()
}

data class SubscribesViewState(
    val progressProgressState: ProgressState,
    val searchQuery: String = "",
    val searchState: SearchState = SearchState.Idle,
) {
    /** Author (blog) search; [Idle] while the query is blank — the subscriptions are shown. */
    sealed class SearchState {
        data object Idle : SearchState()
        data object Loading : SearchState()
        data class Loaded(val blogs: ImmutableList<Blog>) : SearchState()
        data class Error(val description: String) : SearchState()
    }

    sealed class ProgressState {
        data object Init : ProgressState()
        data object Loading : ProgressState()
        data class Loaded(
            val items: ImmutableList<SubscribeItem>,
            val myBlog: Blog?,
        ) : ProgressState()
        data class Error(val description: String) : ProgressState()
    }
}

class SubscribesComponentImpl(
    componentContext: ComponentContext
) : BaseComponent<SubscribesViewState, Any>(
    componentContext,
    SubscribesViewState(SubscribesViewState.ProgressState.Init)
), SubscribesComponent {
    private val settingsRepository by Inject.lazy<SettingsRepository>()
    private val subscribesRepository by Inject.lazy<SubscribesRepository>()
    private val profileRepository by Inject.lazy<ProfileRepository>()
    private val navigationRouter by Inject.lazy<NavigationRouter>()
    private var fetchJob: Job? = null
    private var searchJob: Job? = null

    init {
        subscribeToken()
        scope.launch {
            subscribesRepository.changes.collect { fetchSubscribes() }
        }
    }

    private fun subscribeToken() {
        scope.launch {
            settingsRepository.tokenFlow.collect { token ->
                if (token != null)
                    fetchSubscribes()
            }
        }
    }

    private fun fetchSubscribes() {
        viewState =
            viewState.copy(progressProgressState = SubscribesViewState.ProgressState.Loading)

        fetchJob?.cancel()
        fetchJob = scope.launch {
            val subsDeferred = async { subscribesRepository.getSubscribes() }
            val myBlogDeferred = async { fetchMyBlog() }
            val subsResponse = subsDeferred.await()
            val myBlog = myBlogDeferred.await()

            if (subsResponse.isFailure) {
                viewState = viewState.copy(
                    progressProgressState = SubscribesViewState.ProgressState.Error(
                        subsResponse.exceptionOrNull()?.messageOrThrow() ?: "Ошибка загрузки"
                    )
                )
                return@launch
            }
            viewState = viewState.copy(
                progressProgressState = SubscribesViewState.ProgressState.Loaded(
                    items = subsResponse.getOrDefault(emptyList()).toImmutableList(),
                    myBlog = myBlog,
                )
            )
        }
    }

    private suspend fun fetchMyBlog(): Blog? {
        val blogUrl = profileRepository.getProfile().getOrNull()?.blogUrl ?: return null
        return subscribesRepository.getMyBlog(blogUrl).getOrNull()
    }

    override fun refresh() {
        scope.launch {
            val token = settingsRepository.getAccessToken() ?: unauthorizedError()
            fetchSubscribes()
        }
    }

    override fun onItemClicked(item: SubscribeItem) {
        navigationRouter.navigateTo(NavigationTree.Blog(item.blog))
    }

    override fun onMyBlogClicked(blog: Blog) {
        navigationRouter.navigateTo(NavigationTree.Blog(blog))
    }

    override fun onRepeatClicked() {
        refresh()
    }

    override fun onSearchQueryChange(query: String) {
        if (query == viewState.searchQuery) return
        viewState = viewState.copy(searchQuery = query)
        searchBlogs(query, debounce = true)
    }

    override fun onSearchRepeatClicked() {
        searchBlogs(viewState.searchQuery, debounce = false)
    }

    override fun onSearchResultClicked(blog: Blog) {
        navigationRouter.navigateTo(NavigationTree.Blog(blog))
    }

    private fun searchBlogs(query: String, debounce: Boolean) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            viewState = viewState.copy(searchState = SubscribesViewState.SearchState.Idle)
            return
        }
        // Hide the previous results right away: only the request itself is debounced.
        viewState = viewState.copy(searchState = SubscribesViewState.SearchState.Loading)
        searchJob = scope.launch {
            if (debounce) delay(SEARCH_DEBOUNCE_MS)
            val result = subscribesRepository.searchBlogs(trimmed)
            // fetchOrError also turns cancellation into a failure: a newer query wins.
            ensureActive()
            viewState = viewState.copy(
                searchState = result.fold(
                    onSuccess = { SubscribesViewState.SearchState.Loaded(it.toImmutableList()) },
                    onFailure = {
                        SubscribesViewState.SearchState.Error(it.messageOrThrow())
                    }
                )
            )
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 500L
    }
}