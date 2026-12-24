package org.jellyfin.mobile.player.ui

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isInvisible
import androidx.media3.common.Player
import androidx.media3.common.Tracks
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
internal class AssOverlay(private val viewport: PlayerView, private val ass: AssHandler) :
    ViewGroup(viewport.context), Player.Listener {
    private var player: Player? = null
    private val normal by lazy { AssSubtitleTextureView(context, ass) }
    private val zoomed by lazy { ZoomedAssView(viewport, ass) }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // TextureView starts and stops its render thread on the main thread.
        ass.videoTimeCallback = { time -> post { render(time) } }
    }

    override fun onTracksChanged(tracks: Tracks) {
        // A paused player sends no timestamp when the user switches tracks.
        render(ass.videoTime)
    }

    private fun render(time: Long) {
        // libass does not resend an unchanged line when the user reselects the same track.
        isInvisible = ass.track == null
        if (isInvisible) return
        val renderer = getChildAt(0) as? AssSubtitleRender
        if (renderer != null) {
            renderer.requestRender(time)
        } else if (time >= 0 && viewport.player?.videoSize?.width != 0) {
            requestLayout()
        }
    }

    override fun onDetachedFromWindow() {
        ass.videoTimeCallback = null
        player?.removeListener(this)
        player = null
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        if (player !== viewport.player) {
            player?.removeListener(this)
            player = viewport.player
            player?.addListener(this)
        }
        // The first video resize can clear a static subtitle drawn before playback starts.
        val videoReady = ass.videoTime >= 0 && player?.videoSize?.width != 0
        val current = getChildAt(0)
        if (current == null && (ass.track == null || !videoReady)) return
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
