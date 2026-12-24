package org.jellyfin.mobile.player.ui

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.widget.AssSubtitleRender
import io.github.peerless2012.ass.media.widget.AssSubtitleTextureView

internal fun PlayerView.setupSubtitles(assHandler: AssHandler?) {
    val subtitles = subtitleView ?: return
    val resize = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (subtitles.width == 0 || subtitles.height == 0) return@OnLayoutChangeListener
        // PGS bitmaps need the same scale on both axes.
        val scale = minOf(1f, width.toFloat() / subtitles.width, height.toFloat() / subtitles.height)
        subtitles.scaleX = scale
        subtitles.scaleY = scale
    }
    addOnLayoutChangeListener(resize)
    subtitles.addOnLayoutChangeListener(resize)

    val frame = subtitles.parent as? AspectRatioFrameLayout ?: return
    if (assHandler != null) frame.addView(AssOverlay(this, assHandler), frame.indexOfChild(subtitles) + 1)
}

@SuppressLint("ViewConstructor") // The overlay needs the player and its ASS handler.
internal class AssOverlay(private val viewport: PlayerView, private val ass: AssHandler) : ViewGroup(viewport.context) {
    private val normal by lazy { AssSubtitleTextureView(context, ass) }
    private val zoomed by lazy { ZoomedAssView(viewport, ass) }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // TextureView starts and stops its render thread on the main thread.
        ass.videoTimeCallback = { time ->
            post {
                val renderer = getChildAt(0) as? AssSubtitleRender
                if (renderer != null) {
                    renderer.requestRender(time)
                } else if (time >= 0 && viewport.player?.videoSize?.width != 0) {
                    requestLayout()
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        ass.videoTimeCallback = null
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        // The first video resize can clear a static subtitle drawn before playback starts.
        val current = getChildAt(0)
        if (current == null && (ass.videoTime < 0 || viewport.player?.videoSize?.width == 0)) return
        val cropped = width > viewport.width || height > viewport.height
        val view = if (cropped) zoomed else normal
        if (current !== view) {
            removeAllViewsInLayout()
            addViewInLayout(view, 0, generateDefaultLayoutParams())
            if (view is AssSubtitleTextureView) {
                // A paused player sends no timestamp when the OpenGL texture becomes available.
                view.post {
                    if (view.isAttachedToWindow) view.requestRender(ass.videoTime)
                }
            }
        }
        view.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, width, height)
    }
}
