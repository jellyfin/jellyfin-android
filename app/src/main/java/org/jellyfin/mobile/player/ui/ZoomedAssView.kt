package org.jellyfin.mobile.player.ui

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.peerless2012.ass.AssTex
import io.github.peerless2012.ass.AssTexType
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.widget.AssSubtitleRender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.TimeUnit

@SuppressLint("ViewConstructor") // The overlay supplies the viewport and ASS handler.
internal class ZoomedAssView(
    private val viewport: View,
    private val ass: AssHandler,
) : View(viewport.context), AssSubtitleRender {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val destination = RectF()
    private val timestamps = Channel<Long>(Channel.CONFLATED)
    private var job: Job? = null
    private var images: Array<AssTex>? = null
    private var bounds = emptyList<Rect>()
    private val resize = OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBounds() }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewport.addOnLayoutChangeListener(resize)
        timestamps.trySend(ass.videoTime)
        job = CoroutineScope(Dispatchers.Main.immediate).launch { renderSubtitles() }
    }

    override fun requestRender(timestampNanos: Long) {
        // Despite the parameter name, AssHandler sends microseconds.
        timestamps.trySend(timestampNanos)
    }

    private suspend fun renderSubtitles() {
        // OpenGL can consume libass's change flag before the zoomed view draws its first frame.
        val renderer = lazy {
            ass.ass.createRender().apply { setCacheLimit(ass.config.glyphSize, ass.config.cacheSize) }
        }
        try {
            for (us in timestamps) {
                val frameWidth = width
                val frameHeight = height
                val track = ass.track
                if (track == null || frameWidth == 0 || frameHeight == 0) continue
                val video = ass.videoSize
                val frame = withContext(Dispatchers.Default) {
                    val render = renderer.value
                    render.setTrack(track)
                    render.setStorageSize(video.width, video.height)
                    render.setFrameSize(frameWidth, frameHeight)
                    render.renderFrame(TimeUnit.MICROSECONDS.toMillis(us), AssTexType.BITMAP_ALPHA)
                }
                if (frame?.changed != 0 && images !== frame?.images) {
                    images = frame?.images
                    updateBounds()
                }
            }
        } finally {
            if (renderer.isInitialized()) renderer.value.release()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateBounds()
        timestamps.trySend(ass.videoTime)
    }

    override fun onDetachedFromWindow() {
        viewport.removeOnLayoutChangeListener(resize)
        job?.cancel()
        images = null
        bounds = emptyList()
        super.onDetachedFromWindow()
    }

    private fun updateBounds() {
        val left = (width - viewport.width) / 2f
        val top = (height - viewport.height) / 2f
        bounds = images?.let {
            subtitleBounds(it, Rect(left, top, left + viewport.width, top + viewport.height))
        }.orEmpty()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val parts = images ?: return
        parts.forEachIndexed { index, part ->
            val bitmap = part.bitmap ?: return@forEachIndexed
            val target = bounds[index]
            destination.set(target.left, target.top, target.right, target.bottom)
            // libass stores RGBA with inverted alpha. Paint expects ARGB.
            paint.color = part.color.rotateRight(Byte.SIZE_BITS) xor Color.BLACK
            canvas.drawBitmap(bitmap, null, destination, paint)
        }
    }
}

internal fun subtitleBounds(parts: Array<AssTex>, viewport: Rect): List<Rect> {
    val layers = parts.map { Rect(it.x.toFloat(), it.y.toFloat(), (it.x + it.w).toFloat(), (it.y + it.h).toFloat()) }
    if (layers.all { viewport.contains(it) }) return layers
    val indices = layers.indices.filterNot { layers[it].isEmpty }
    val groups = layers.indices.toMutableList()
    val result = layers.toMutableList()
    val paths = layers.toMutableList()

    do {
        for (members in indices.groupBy { groups[it] }.values) {
            val bounds = members.map { layers[it] }.reduce(Rect::union)
            if (viewport.contains(bounds)) continue
            val target = bounds.fitInside(viewport)
            val scale = target.width / bounds.width
            for (index in members) {
                val layer = layers[index]
                result[index] = Rect(target.topLeft + (layer.topLeft - bounds.topLeft) * scale, layer.size * scale)
                paths[index] = layer.union(result[index])
            }
        }
    } while (mergeOverlappingLayers(indices, paths, groups))
    return result
}

// Merge all intersecting paths before moving any layer so drawing order cannot affect placement.
private fun mergeOverlappingLayers(indices: List<Int>, paths: List<Rect>, groups: MutableList<Int>): Boolean {
    var merged = false
    for ((position, i) in indices.withIndex()) {
        for (previous in 0 until position) {
            val j = indices[previous]
            if (groups[i] == groups[j] || !paths[i].overlaps(paths[j])) continue
            Collections.replaceAll(groups, groups[i], groups[j])
            merged = true
        }
    }
    return merged
}

private fun Rect.contains(other: Rect) =
    left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

private fun Rect.union(other: Rect) = Rect(
    minOf(left, other.left),
    minOf(top, other.top),
    maxOf(right, other.right),
    maxOf(bottom, other.bottom),
)

private fun Rect.fitInside(viewport: Rect): Rect {
    val scale = minOf(1f, viewport.width / width, viewport.height / height)
    val size = size * scale
    val x = (center.x - size.width / 2).coerceIn(viewport.left, maxOf(viewport.left, viewport.right - size.width))
    val y = (center.y - size.height / 2).coerceIn(viewport.top, maxOf(viewport.top, viewport.bottom - size.height))
    return Rect(Offset(x, y), size)
}
