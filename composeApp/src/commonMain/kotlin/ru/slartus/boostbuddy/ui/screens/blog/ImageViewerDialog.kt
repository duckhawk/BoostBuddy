package ru.slartus.boostbuddy.ui.screens.blog

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.seiko.imageloader.rememberImagePainter
import ru.slartus.boostbuddy.ui.common.LocalPlatformConfiguration

private const val MAX_ZOOM = 6f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** A post image on the whole screen: pinch or double tap to zoom, drag to pan. */
@Composable
internal fun ImageViewerDialog(url: String, onDismiss: () -> Unit) {
    val platformConfiguration = LocalPlatformConfiguration.current
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val newZoom = (zoom * gestureZoom).coerceIn(1f, MAX_ZOOM)
                        offset = zoomedOffset(offset, centroid, pan, zoom, newZoom, size)
                        zoom = newZoom
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            val newZoom = if (zoom > 1f) 1f else DOUBLE_TAP_ZOOM
                            offset = zoomedOffset(offset, tap, Offset.Zero, zoom, newZoom, size)
                            zoom = newZoom
                        }
                    )
                }
        ) {
            Image(
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = offset.x
                    translationY = offset.y
                },
                contentScale = ContentScale.Fit,
                painter = rememberImagePainter(url),
                contentDescription = "Изображение",
            )
            Row(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                IconButton(
                    onClick = {
                        platformConfiguration.downloadFile(
                            url = url,
                            fileName = imageFileName(url),
                            mimeType = "image/jpeg",
                            onError = null,
                        )
                    }
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = "Скачать", tint = Color.White)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = Color.White)
                }
            }
        }
    }
}

/**
 * Offset of the image (scaled around the center of [size]) after a gesture: the point under
 * [centroid] stays under the fingers, and the image edges do not leave the screen edges.
 */
internal fun zoomedOffset(
    offset: Offset,
    centroid: Offset,
    pan: Offset,
    oldZoom: Float,
    newZoom: Float,
    size: IntSize,
): Offset {
    val center = Offset(size.width / 2f, size.height / 2f)
    val fromCenter = centroid - center
    val moved = fromCenter - (fromCenter - offset) * (newZoom / oldZoom) + pan
    val limit = size.toSize() * ((newZoom - 1f) / 2f)
    return Offset(
        moved.x.coerceIn(-limit.width, limit.width),
        moved.y.coerceIn(-limit.height, limit.height),
    )
}

internal fun imageFileName(url: String): String {
    val name = url.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/')
        .replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifEmpty { "image" }
    return "$name.jpg".takeIf { '.' !in name } ?: name
}
