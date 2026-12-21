package ru.slartus.boostbuddy.data.repositories

import com.russhwolf.settings.ObservableSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class WatchHistoryItem(
    val blogUrl: String,
    val postId: String,
    val videoId: String,
    val title: String,
    val postTitle: String? = null,
    val authorName: String? = null,
    val previewUrl: String,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val watchedAt: Long,
)

internal interface WatchHistoryStorage {
    fun read(): String?
    fun write(value: String?)
}

internal class SettingsWatchHistoryStorage(private val settings: ObservableSettings) : WatchHistoryStorage {
    override fun read(): String? = settings.getStringOrNull(KEY)

    override fun write(value: String?) {
        if (value == null) settings.remove(KEY) else settings.putString(KEY, value)
    }

    private companion object {
        const val KEY = "watch_history"
    }
}

/**
 * Local watch history. The in-memory list is the source of truth: changes apply immediately and
 * in call order; the latest snapshot is written to [storage] by a single collector on [scope],
 * so an older snapshot can never overwrite a newer one (e.g. a late position update after
 * "clear").
 */
internal class WatchHistoryRepository(
    private val storage: WatchHistoryStorage,
    private val json: Json,
    scope: CoroutineScope,
) {
    private val _items = MutableStateFlow(decodeWatchHistory(json, storage.read()))
    val items: StateFlow<List<WatchHistoryItem>> = _items.asStateFlow()

    init {
        // UNDISPATCHED: subscribe right here, so drop(1) skips exactly the loaded snapshot and
        // not a change made right after construction (e.g. clear() on logout).
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            _items.drop(1).collect { items ->
                storage.write(if (items.isEmpty()) null else json.encodeToString(items))
            }
        }
    }

    fun find(videoId: String): WatchHistoryItem? = _items.value.find { it.videoId == videoId }

    fun upsert(item: WatchHistoryItem) {
        _items.update { upsertWatchHistory(it, item) }
    }

    fun remove(videoId: String) {
        _items.update { items -> items.filter { it.videoId != videoId } }
    }

    fun clear() {
        _items.value = emptyList()
    }
}

internal const val WATCH_HISTORY_MAX_ITEMS = 100

internal fun decodeWatchHistory(json: Json, value: String?): List<WatchHistoryItem> =
    value?.let { runCatching { json.decodeFromString<List<WatchHistoryItem>>(it) }.getOrNull() }
        .orEmpty()

internal fun upsertWatchHistory(
    items: List<WatchHistoryItem>,
    item: WatchHistoryItem,
): List<WatchHistoryItem> = buildList {
    add(item)
    addAll(items.filter { it.videoId != item.videoId })
}.take(WATCH_HISTORY_MAX_ITEMS)

internal fun WatchHistoryItem.positionText(): String {
    val totalSeconds = (positionMs / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = (totalSeconds % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds" else "$minutes:$seconds"
}

internal fun WatchHistoryItem.isFinished(): Boolean =
    durationMs > 0 && durationMs - positionMs <= 30_000
