package ru.slartus.boostbuddy.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.Center
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.seiko.imageloader.rememberImagePainter
import kotlinx.collections.immutable.ImmutableList
import ru.slartus.boostbuddy.components.subscribes.SubscribesComponent
import ru.slartus.boostbuddy.components.subscribes.SubscribesViewState
import ru.slartus.boostbuddy.data.repositories.Blog
import ru.slartus.boostbuddy.data.repositories.SubscribeItem
import ru.slartus.boostbuddy.ui.widgets.EmptyView
import ru.slartus.boostbuddy.ui.widgets.ErrorView
import ru.slartus.boostbuddy.ui.widgets.LoaderView

private const val MY_BLOG_SUBTITLE = "мой блог"

internal object SubscribesScreenTestTags {
    const val SEARCH_FIELD = "subscribes_search_field"
    const val SEARCH_CLEAR = "subscribes_search_clear"
    const val SEARCH_RESULTS = "subscribes_search_results"
}

/**
 * @param isVisible false while the screen is in a closed drawer: its content stays composed,
 * so the author search field must not keep the focus (and the keyboard) there.
 */
@Composable
internal fun SubscribesScreen(component: SubscribesComponent, isVisible: Boolean = true) {
    val state by component.viewStates.subscribeAsState()
    Column(modifier = Modifier.fillMaxSize()) {
        AuthorSearchField(
            query = state.searchQuery,
            onQueryChange = component::onSearchQueryChange,
            isVisible = isVisible,
        )
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Center
        ) {
            if (state.searchQuery.isBlank()) {
                SubscribesContent(state, component)
            } else {
                SearchContent(state.searchState, component)
            }
        }
    }
}

@Composable
private fun AuthorSearchField(query: String, onQueryChange: (String) -> Unit, isVisible: Boolean) {
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(isVisible) {
        if (!isVisible && isFocused) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .focusProperties { canFocus = isVisible }
            .onFocusChanged { isFocused = it.isFocused }
            .testTag(SubscribesScreenTestTags.SEARCH_FIELD),
        placeholder = { Text("Поиск авторов") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    modifier = Modifier.testTag(SubscribesScreenTestTags.SEARCH_CLEAR),
                    onClick = { onQueryChange("") },
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Очистить")
                }
            }
        },
        singleLine = true,
    )
}

@Composable
private fun SearchContent(
    searchState: SubscribesViewState.SearchState,
    component: SubscribesComponent,
) {
    when (searchState) {
        SubscribesViewState.SearchState.Idle,
        SubscribesViewState.SearchState.Loading -> LoaderView()

        is SubscribesViewState.SearchState.Error -> ErrorView(
            message = searchState.description,
            onRepeatClick = component::onSearchRepeatClicked
        )

        is SubscribesViewState.SearchState.Loaded -> if (searchState.blogs.isEmpty()) {
            EmptyView()
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(SubscribesScreenTestTags.SEARCH_RESULTS),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(searchState.blogs, key = { it.blogUrl }) { blog ->
                    BlogView(blog, onClick = { component.onSearchResultClicked(blog) })
                }
            }
        }
    }
}

@Composable
private fun SubscribesContent(state: SubscribesViewState, component: SubscribesComponent) {
    when (val progressState = state.progressProgressState) {
        is SubscribesViewState.ProgressState.Error -> ErrorView(
            message = progressState.description,
            onRepeatClick = { component.onRepeatClicked() }
        )

        SubscribesViewState.ProgressState.Init,
        SubscribesViewState.ProgressState.Loading -> LoaderView()

        is SubscribesViewState.ProgressState.Loaded -> SubscribesView(
            items = progressState.items,
            myBlog = progressState.myBlog,
            onItemClicked = component::onItemClicked,
            onMyBlogClicked = component::onMyBlogClicked,
        )
    }
}


@Composable
private fun SubscribesView(
    items: ImmutableList<SubscribeItem>,
    myBlog: Blog?,
    onItemClicked: (SubscribeItem) -> Unit,
    onMyBlogClicked: (Blog) -> Unit,
) {
    if (items.isEmpty() && myBlog == null) {
        EmptyView()
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (myBlog != null) {
                item("my_blog_${myBlog.blogUrl}") {
                    MyBlogView(myBlog, onClick = { onMyBlogClicked(myBlog) })
                }
                if (items.isNotEmpty()) {
                    item("my_blog_divider") {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }
            items(items) { item ->
                BlogView(item.blog, onClick = { onItemClicked(item) })
            }
        }
    }
}

@Composable
private fun MyBlogView(blog: Blog, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.onPrimary)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = CenterVertically
    ) {
        if (blog.owner.avatarUrl != null) {
            Image(
                modifier = Modifier.size(64.dp),
                painter = rememberImagePainter(blog.owner.avatarUrl),
                contentDescription = "avatar",
            )
            Spacer(modifier = Modifier.size(8.dp))
        }

        Column {
            Text(
                modifier = Modifier.fillMaxWidth(),
                text = blog.title.ifEmpty { null } ?: blog.owner.name,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                modifier = Modifier.fillMaxWidth(),
                text = MY_BLOG_SUBTITLE,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun BlogView(blog: Blog, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.onPrimary)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = CenterVertically
    ) {
        if (blog.owner.avatarUrl != null) {
            Image(
                modifier = Modifier.size(64.dp),
                painter = rememberImagePainter(blog.owner.avatarUrl),
                contentDescription = "avatar",
            )
            Spacer(modifier = Modifier.size(8.dp))
        }

        Column {
            Text(
                modifier = Modifier.fillMaxWidth(),
                text = blog.owner.name,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(2.dp))
            Text(
                modifier = Modifier.fillMaxWidth(),
                text = blog.title,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}