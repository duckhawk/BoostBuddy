package ru.slartus.boostbuddy.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.seiko.imageloader.rememberImagePainter
import ru.slartus.boostbuddy.components.history.HistoryComponent
import ru.slartus.boostbuddy.data.repositories.WatchHistoryItem
import ru.slartus.boostbuddy.data.repositories.isFinished
import ru.slartus.boostbuddy.data.repositories.positionText
import ru.slartus.boostbuddy.ui.widgets.EmptyView
import ru.slartus.boostbuddy.utils.dateTimeFromUnix
import ru.slartus.boostbuddy.utils.toHumanString

internal object HistoryScreenTestTags {
    const val LIST = "history_list"
    const val ITEM = "history_item"
    const val CLEAR = "history_clear"
    const val ERROR = "history_error"
    const val BACK = "history_back"
    const val REMOVE = "history_item_remove"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryScreen(component: HistoryComponent) {
    val state by component.viewStates.subscribeAsState()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("История просмотров") },
            navigationIcon = {
                IconButton(
                    modifier = Modifier.testTag(HistoryScreenTestTags.BACK),
                    onClick = component::onBackClicked,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                }
            },
            actions = {
                if (state.items.isNotEmpty()) {
                    IconButton(
                        modifier = Modifier.testTag(HistoryScreenTestTags.CLEAR),
                        onClick = component::onClearClicked,
                    ) {
                        Icon(Icons.Default.DeleteSweep, "Очистить историю")
                    }
                }
            },
        )
        state.error?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag(HistoryScreenTestTags.ERROR),
            )
        }
        if (state.items.isEmpty()) {
            EmptyView()
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag(HistoryScreenTestTags.LIST),
            ) {
                items(state.items, key = { it.videoId }) { item ->
                    HistoryRow(
                        item = item,
                        loading = state.loadingVideoId == item.videoId,
                        onClick = { component.onItemClicked(item) },
                        onRemove = { component.onRemoveClicked(item.videoId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    item: WatchHistoryItem,
    loading: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        var focused by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .then(
                    if (focused) Modifier.border(1.dp, MaterialTheme.colorScheme.error)
                    else Modifier
                )
                .clickable(onClick = onClick)
                .testTag(HistoryScreenTestTags.ITEM),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    painter = rememberImagePainter(item.previewUrl),
                    contentDescription = "Превью",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(140.dp).height(80.dp),
                )
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    item.postTitle?.takeIf { it.isNotBlank() } ?: item.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                item.authorName?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Text(
                    if (item.isFinished()) "просмотрено"
                    else "остановились на ${item.positionText()}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = dateTimeFromUnix(item.watchedAt / 1000).toHumanString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                if (item.durationMs > 0) {
                    LinearProgressIndicator(
                        progress = { (item.positionMs.toFloat() / item.durationMs).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        IconButton(
            modifier = Modifier.testTag(HistoryScreenTestTags.REMOVE),
            onClick = onRemove,
            enabled = !loading,
        ) {
            Icon(Icons.Default.Close, "Удалить из истории")
        }
    }
}
