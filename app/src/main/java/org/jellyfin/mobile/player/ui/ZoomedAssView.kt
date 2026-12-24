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
    private var frame: SubtitleFrame? = null
    private val resize = OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> requestRender(ass.videoTime) }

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
                val visible = visibleArea()
                val previous = frame
                val next = withContext(Dispatchers.Default) {
                    val render = renderer.value
                    render.setTrack(track)
                    render.setStorageSize(video.width, video.height)
                    render.setFrameSize(frameWidth, frameHeight)
                    val rendered = render.renderFrame(TimeUnit.MICROSECONDS.toMillis(us), AssTexType.BITMAP_ALPHA)
                    val parts = if (rendered?.changed == 0) previous?.images else rendered?.images
                    when {
                        parts == null -> null
                        previous?.images === parts && previous.viewport == visible -> previous
                        else -> SubtitleFrame(parts, visible)
                    }
                }
                if (next !== previous) {
                    frame = next
                    invalidate()
                }
            }
        } finally {
            if (renderer.isInitialized()) renderer.value.release()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        requestRender(ass.videoTime)
    }

    override fun onDetachedFromWindow() {
        viewport.removeOnLayoutChangeListener(resize)
        job?.cancel()
        frame = null
        super.onDetachedFromWindow()
    }

    private fun visibleArea(): Rect {
        val left = (width - viewport.width) / 2f
        val top = (height - viewport.height) / 2f
        return Rect(left, top, left + viewport.width, top + viewport.height)
    }

    override fun onDraw(canvas: Canvas) {
        val current = frame ?: return
        current.images.forEachIndexed { index, part ->
            val bitmap = part.bitmap ?: return@forEachIndexed
            val target = current.bounds[index]
            destination.set(target.left, target.top, target.right, target.bottom)
            // libass stores RGBA with inverted alpha. Paint expects ARGB.
            paint.color = part.color.rotateRight(Byte.SIZE_BITS) xor Color.BLACK
            canvas.drawBitmap(bitmap, null, destination, paint)
        }
    }
}

private class SubtitleFrame(val images: Array<AssTex>, val viewport: Rect) {
    val bounds = subtitleBounds(images, viewport)
}

internal fun subtitleBounds(parts: Array<AssTex>, viewport: Rect): List<Rect> {
    val layers = parts.map { Rect(it.x.toFloat(), it.y.toFloat(), (it.x + it.w).toFloat(), (it.y + it.h).toFloat()) }
    if (layers.all { viewport.contains(it) }) return layers
    val layout = layers.map { SubtitleLayer(it, viewport) }
    val active = layout.filterNot { it.original.isEmpty }.toTypedArray()
    do {
        for (layer in active) layer.place()
    } while (mergeOverlappingLayers(active))
    return layout.map { it.bounds }
}

private class SubtitleLayer(val original: Rect, viewport: Rect) {
    var group = LayerGroup(original, viewport)
    var bounds = original
    var path = original
    var pathChanged = true

    fun place() {
        bounds = group.place(original)
        val movement = original.union(bounds)
        pathChanged = pathChanged || path != movement
        path = movement
    }
}

private class LayerGroup(private val bounds: Rect, private val viewport: Rect) {
    private val target = if (bounds.isEmpty || viewport.contains(bounds)) bounds else bounds.fitInside(viewport)
    private val scale = if (bounds.isEmpty) 1f else target.width / bounds.width
    private val offset = target.topLeft - bounds.topLeft

    fun mergeWith(other: LayerGroup, layers: Array<SubtitleLayer>) {
        val combined = LayerGroup(bounds.union(other.bounds), viewport)
        for (part in layers) {
            if (part.group === this || part.group === other) part.group = combined
        }
    }

    fun place(layer: Rect): Rect {
        if (target == bounds) return layer
        if (scale == 1f) return layer.translate(offset)
        return Rect(target.topLeft + (layer.topLeft - bounds.topLeft) * scale, layer.size * scale)
    }
}

// Merge intersecting paths in batches so drawing order cannot affect placement.
private fun mergeOverlappingLayers(layers: Array<SubtitleLayer>): Boolean {
    var merged = false
    for (layer in layers) {
        if (!layer.pathChanged) continue
        layer.pathChanged = false
        for (other in layers) {
            if (layer.group === other.group || !layer.path.overlaps(other.path)) continue
            layer.group.mergeWith(other.group, layers)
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
