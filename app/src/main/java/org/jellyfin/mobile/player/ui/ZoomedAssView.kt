package org.jellyfin.mobile.player.ui

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import io.github.peerless2012.ass.AssTex
import io.github.peerless2012.ass.AssTexType
import io.github.peerless2012.ass.media.AssHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

@SuppressLint("ViewConstructor") // Only PlayerZoomController creates this view with the active player and ASS handler.
internal class ZoomedAssView(private val viewport: View, private val ass: AssHandler) : View(viewport.context) {
    private val paint = Paint()
    private val time = MutableStateFlow(-1L)
    private var job: Job? = null
    private var images: Array<AssTex>? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        time.value = ass.videoTime
        ass.videoTimeCallback = { time.value = it }
        job = CoroutineScope(Dispatchers.Main.immediate).launch {
            time.collect { us ->
                val frame = ass.render?.let { renderer ->
                    withContext(Dispatchers.Default) {
                        renderer.renderFrame(TimeUnit.MICROSECONDS.toMillis(us), AssTexType.BITMAP_ALPHA)
                    }
                }
                if (frame == null && images == null) return@collect
                if (frame?.changed == 0 && images != null) return@collect
                images = frame?.images
                invalidate()
            }
        }
    }

    override fun onDetachedFromWindow() {
        ass.videoTimeCallback = null
        job?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val parts = images ?: return
        val left = (width - viewport.width) / 2
        val top = (height - viewport.height) / 2
        // libass draws the outline, shadow and fill separately. Move cropped layers together.
        val dx = subtitleOffsets(parts, left, left + viewport.width, horizontal = true)
        val dy = subtitleOffsets(parts, top, top + viewport.height, horizontal = false)
        parts.forEachIndexed { index, part ->
            val bitmap = part.bitmap ?: return@forEachIndexed
            // libass stores RGBA with inverted alpha. Paint expects ARGB.
            paint.color = part.color.rotateRight(Byte.SIZE_BITS) xor Color.BLACK
            canvas.drawBitmap(bitmap, (part.x + dx[index]).toFloat(), (part.y + dy[index]).toFloat(), paint)
        }
    }
}

internal fun subtitleOffsets(parts: Array<AssTex>, start: Int, end: Int, horizontal: Boolean): IntArray {
    val result = IntArray(parts.size)
    fun position(p: AssTex) = if (horizontal) p.x else p.y
    fun size(p: AssTex) = if (horizontal) p.w else p.h

    fun shiftFromEdge(direction: Int, distance: (AssTex) -> Int) {
        if (parts.none { distance(it) < 0 }) return
        val moved = mutableListOf<Int>()
        var edge = 0
        for (i in parts.indices.sortedBy { distance(parts[it]) }) {
            val gap = distance(parts[i])
            if (gap >= edge) break
            var shift = -gap
            for (j in moved) {
                val previous = direction * result[j]
                val movedEnd = distance(parts[j]) + size(parts[j]) + previous
                if (gap < movedEnd && overlaps(parts[i], parts[j], horizontal)) {
                    shift = maxOf(shift, previous)
                }
            }
            if (shift > 0) {
                result[i] = direction * shift
                moved.add(i)
                edge = maxOf(edge, gap + size(parts[i]) + shift)
            }
        }
    }

    shiftFromEdge(1) { position(it) - start }
    shiftFromEdge(-1) { end - position(it) - size(it) }
    return result
}

// A vertical shift can only push layers that share horizontal space, and vice versa.
private fun overlaps(a: AssTex, b: AssTex, horizontal: Boolean) = if (horizontal) {
    a.y < b.y + b.h && b.y < a.y + a.h
} else {
    a.x < b.x + b.w && b.x < a.x + a.w
}
