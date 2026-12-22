package ru.slartus.boostbuddy.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import ru.slartus.boostbuddy.components.bookmarks.BookmarksComponent
import ru.slartus.boostbuddy.data.repositories.Bookmark
import ru.slartus.boostbuddy.ui.widgets.EmptyView
import ru.slartus.boostbuddy.utils.dateTimeFromUnix
import ru.slartus.boostbuddy.utils.toHumanString

internal object BookmarksScreenTestTags {
    const val ITEM = "bookmarks_item"
    const val REMOVE = "bookmarks_item_remove"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookmarksScreen(component: BookmarksComponent) {
    val state by component.viewStates.subscribeAsState()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Закладки") },
            navigationIcon = {
                IconButton(onClick = component::onBackClicked) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                }
            },
        )
        state.error?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (state.items.isEmpty()) {
            EmptyView()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(state.items, key = { it.postId }) { item ->
                    BookmarkRow(
                        item = item,
                        loading = state.loadingPostId == item.postId,
                        onClick = { component.onItemClicked(item) },
                        onRemove = { component.onRemoveClicked(item.postId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkRow(
    item: Bookmark,
    loading: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .then(if (focused) Modifier.border(1.dp, MaterialTheme.colorScheme.error) else Modifier)
                .clickable(onClick = onClick)
                .testTag(BookmarksScreenTestTags.ITEM)
                .padding(vertical = 6.dp)
        ) {
            Text(
                text = item.title.ifBlank { "Пост без названия" },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "${item.authorName} · ${dateTimeFromUnix(item.addedAt).toHumanString()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (loading) {
            CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp))
        } else {
            IconButton(
                modifier = Modifier.testTag(BookmarksScreenTestTags.REMOVE),
                onClick = onRemove,
            ) {
                Icon(Icons.Default.Close, "Удалить из закладок")
            }
        }
    }
}
