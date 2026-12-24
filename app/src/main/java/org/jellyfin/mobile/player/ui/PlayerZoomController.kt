package org.jellyfin.mobile.player.ui

import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

internal class PlayerZoomController(private val playerView: PlayerView) {
    private val subtitles = playerView.subtitleView
    private val contentFrame = subtitles?.parent as? AspectRatioFrameLayout
    private val subtitleIndex = contentFrame?.indexOfChild(subtitles)

    fun setZoomEnabled(enabled: Boolean) {
        playerView.resizeMode = if (enabled) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT

        // Media3 crops the entire content frame in zoom mode. Keep captions above the video
        // but below the controls, and restore their position relative to the video in fit mode.
        val view = subtitles ?: return
        val frame = contentFrame ?: return
        val index = subtitleIndex ?: return
        if (frame.parent !== playerView) return

        if (enabled && view.parent === frame) {
            frame.removeView(view)
            playerView.addView(view, playerView.indexOfChild(frame) + 1)
        } else if (!enabled && view.parent === playerView) {
            playerView.removeView(view)
            frame.addView(view, index)
        }
    }
}
