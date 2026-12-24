package org.jellyfin.mobile.player.ui

import android.view.View
import androidx.media3.ui.PlayerView

internal fun PlayerView.fitSubtitlesToViewport() {
    val subtitles = subtitleView ?: return
    val resize = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (subtitles.width == 0 || subtitles.height == 0) return@OnLayoutChangeListener
        val visibleWidth = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        val visibleHeight = (height - paddingTop - paddingBottom).coerceAtLeast(0)
        // PGS bitmaps need the same scale on both axes.
        val scale = minOf(1f, visibleWidth.toFloat() / subtitles.width, visibleHeight.toFloat() / subtitles.height)
        subtitles.scaleX = scale
        subtitles.scaleY = scale
        // Keep dialogue at the bottom when zoom crops the sides of the video.
        subtitles.translationY = (minOf(visibleHeight, subtitles.height) - subtitles.height * scale) / 2f
    }
    addOnLayoutChangeListener(resize)
    subtitles.addOnLayoutChangeListener(resize)
}
