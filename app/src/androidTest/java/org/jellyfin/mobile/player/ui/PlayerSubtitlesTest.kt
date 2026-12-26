package org.jellyfin.mobile.player.ui

import android.graphics.RectF
import android.view.ContextThemeWrapper
import android.view.View.MeasureSpec
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import org.jellyfin.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.FutureTask

class PlayerSubtitlesTest {
    @Test
    fun zoomFitsSubtitlesWithoutStretchingBitmaps() = withPlayer { player ->
        val subtitles = requireNotNull(player.subtitleView)
        val frame = subtitles.parent as AspectRatioFrameLayout
        player.fitSubtitlesToViewport()

        frame.setAspectRatio(16f / 9)
        player.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        player.layoutAt(1080, 923)
        val bounds = RectF(0f, 0f, subtitles.width.toFloat(), subtitles.height.toFloat())
        subtitles.matrix.mapRect(bounds)
        assertEquals(1080f, bounds.width(), 1f)
        assertEquals(923f, bounds.bottom, 1f)

        player.layoutAt(2400, 1080)
        assertTrue(frame.height > player.height)
        assertEquals(frame.width, subtitles.width)
        assertEquals(0f, subtitles.translationY, 1f)
        assertEquals(player.height.toFloat(), subtitles.height * subtitles.scaleY, 1f)
        assertEquals(subtitles.scaleX, subtitles.scaleY, 0f)

        player.setPadding(0, 0, 0, 144)
        player.layoutAt(2400, 1080)
        assertEquals(936f, subtitles.height * subtitles.scaleY, 1f)

        player.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        player.layoutAt(2400, 1080)
        assertEquals(1f, subtitles.scaleY, 0f)
    }

    private fun withPlayer(block: (PlayerView) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val check = FutureTask<Unit> {
            block(PlayerView(ContextThemeWrapper(instrumentation.targetContext, R.style.AppTheme)))
        }
        instrumentation.runOnMainSync(check)
        check.get()
    }

    private fun PlayerView.layoutAt(width: Int, height: Int) {
        fun exact(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
        measure(exact(width), exact(height))
        layout(0, 0, width, height)
    }
}
