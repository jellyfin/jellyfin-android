package org.jellyfin.mobile.player.ui

import android.view.View
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.widget.AssSubtitleView

internal class PlayerZoomController(private val playerView: PlayerView, private val assHandler: AssHandler? = null) {
    private val frame = playerView.subtitleView?.parent as? AspectRatioFrameLayout
    private var assView: View? = null

    init {
        val resize = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val subtitles = playerView.subtitleView ?: return@OnLayoutChangeListener
            if (subtitles.width == 0 || subtitles.height == 0) return@OnLayoutChangeListener
            // PGS bitmaps need the same scale on both axes.
            val scale = minOf(
                1f,
                playerView.width.toFloat() / subtitles.width,
                playerView.height.toFloat() / subtitles.height,
            )
            subtitles.scaleX = scale
            subtitles.scaleY = scale
        }
        playerView.addOnLayoutChangeListener(resize)
        playerView.subtitleView?.addOnLayoutChangeListener(resize)
        setAssView(false)
    }

    fun setZoomEnabled(enabled: Boolean) {
        val mode = if (enabled) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        if (playerView.resizeMode == mode) return
        // libass does not redraw unchanged subtitles when the frame stays the same size.
        val fillsPlayer = frame?.isLaidOut == true &&
            frame.width == playerView.width && frame.height == playerView.height
        if (enabled && assHandler != null && fillsPlayer) return
        playerView.resizeMode = mode
        setAssView(enabled)
    }

    private fun setAssView(zoom: Boolean) {
        if (assHandler == null || frame == null) return
        assView?.let(frame::removeView)
        assView = if (zoom) ZoomedAssView(playerView, assHandler) else AssSubtitleView(playerView.context, assHandler)
        frame.addView(assView, frame.indexOfChild(playerView.subtitleView) + 1)
    }
}
