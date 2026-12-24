package org.jellyfin.mobile.player.ui

import android.view.ContextThemeWrapper
import android.view.View.MeasureSpec
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import org.jellyfin.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.concurrent.FutureTask

class PlayerZoomControllerTest {
    @Test
    fun zoomKeepsSubtitlesInsideViewportAndFitRestoresTheirPosition() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val check = FutureTask<Unit> { checkZoomLayout() }
        instrumentation.runOnMainSync(check)
        check.get()
    }

    private fun checkZoomLayout() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val player = PlayerView(ContextThemeWrapper(context, R.style.AppTheme))
        val subtitles = requireNotNull(player.subtitleView)
        val frame = subtitles.parent as AspectRatioFrameLayout
        val index = frame.indexOfChild(subtitles)
        val controller = PlayerZoomController(player)

        val cases = listOf(
            Triple(1920, 1080, 4f / 3),
            Triple(1920, 1080, 2.4f),
            Triple(2992, 1224, 16f / 9),
        )
        for ((width, height, ratio) in cases) {
            frame.setAspectRatio(ratio)
            controller.setZoomEnabled(true)
            controller.setZoomEnabled(true)
            player.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
            )
            player.layout(0, 0, width, height)

            assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, player.resizeMode)
            assertSame(player, subtitles.parent)
            assertEquals(width, subtitles.width)
            assertEquals(height, subtitles.height)

            controller.setZoomEnabled(false)
            assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT, player.resizeMode)
            assertSame(subtitles, frame.getChildAt(index))
        }
    }
}
