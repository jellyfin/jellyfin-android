package org.jellyfin.mobile.player.ui

import android.view.View
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.widget.AssSubtitleView

internal class PlayerZoomController(private val playerView: PlayerView, private val assHandler: AssHandler? = null) {
    private val subtitles = playerView.subtitleView
    private val frame = subtitles?.parent as? AspectRatioFrameLayout
    private var assView: View? = null

    init {
        val resize = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitSubtitles() }
        playerView.addOnLayoutChangeListener(resize)
        frame?.addOnLayoutChangeListener(resize)
        setAssView(false)
    }

    fun setZoomEnabled(enabled: Boolean) {
        val mode = if (enabled) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        if (playerView.resizeMode == mode) return
        playerView.resizeMode = mode
        setAssView(enabled)
        fitSubtitles()
    }

    private fun fitSubtitles() {
        if (frame == null || subtitles == null || frame.width == 0 || frame.height == 0) return
        // PGS bitmaps use the video's coordinate system. Scale both axes equally.
        val scale = minOf(1f, playerView.width.toFloat() / frame.width, playerView.height.toFloat() / frame.height)
        subtitles.scaleX = scale
        subtitles.scaleY = scale
    }

    private fun setAssView(zoom: Boolean) {
        if (assHandler == null || frame == null) return
        assView?.let(frame::removeView)
        assView = if (zoom) ZoomedAssView(playerView, assHandler) else AssSubtitleView(playerView.context, assHandler)
        frame.addView(assView, frame.indexOfChild(subtitles) + 1)
    }
}
