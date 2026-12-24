package org.jellyfin.mobile.player.ui

import android.graphics.Canvas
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

internal class ZoomedAssView(private val viewport: View, private val ass: AssHandler) : View(viewport.context) {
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
                        renderer.renderFrame(us / 1000, AssTexType.BITMAP_RGBA)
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
        val dx = subtitleOffsets(parts, left, left + viewport.width, { it.x }, { it.w })
        val dy = subtitleOffsets(parts, top, top + viewport.height, { it.y }, { it.h })
        parts.forEachIndexed { index, part ->
            part.bitmap?.let { canvas.drawBitmap(it, (part.x + dx[index]).toFloat(), (part.y + dy[index]).toFloat(), null) }
        }
    }
}

internal fun subtitleOffsets(
    parts: Array<AssTex>,
    start: Int,
    end: Int,
    position: (AssTex) -> Int,
    size: (AssTex) -> Int,
): IntArray {
    val result = IntArray(parts.size)
    val low = start - (parts.minOfOrNull(position) ?: start)
    val high = (parts.maxOfOrNull { position(it) + size(it) } ?: end) - end
    if (low > 0) {
        var edge = start
        for (i in parts.indices.sortedBy { position(parts[it]) }) {
            val x = position(parts[i])
            if (x >= edge) break
            result[i] = low
            edge = maxOf(edge, x + size(parts[i]) + low)
        }
    }
    if (high > 0) {
        var edge = end
        for (i in parts.indices.sortedByDescending { position(parts[it]) + size(parts[it]) }) {
            val x = position(parts[i])
            if (x + size(parts[i]) <= edge) break
            result[i] = -high
            edge = minOf(edge, x - high)
        }
    }
    return result
}
