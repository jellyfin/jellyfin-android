package org.jellyfin.mobile.player.ui

import android.view.ContextThemeWrapper
import android.view.View.MeasureSpec
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import org.jellyfin.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.FutureTask

class PlayerZoomControllerTest {
    @Test
    fun zoomKeepsSubtitlesOnScreenAndFitRestoresThemToTheVideoFrame() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val check = FutureTask<Unit> {
            val player = PlayerView(ContextThemeWrapper(instrumentation.targetContext, R.style.AppTheme))
            val subtitles = requireNotNull(player.subtitleView)
            val frame = subtitles.parent as AspectRatioFrameLayout
            val controller = PlayerZoomController(player)

            frame.setAspectRatio(16f / 9)
            controller.setZoomEnabled(true)
            fun exact(size: Int) = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
            player.measure(exact(2400), exact(1080))
            player.layout(0, 0, 2400, 1080)
            assertTrue(frame.height > player.height)
            assertEquals(player.height, subtitles.height)

            controller.setZoomEnabled(false)
            assertSame(frame, subtitles.parent)
        }
        instrumentation.runOnMainSync(check)
        check.get()
    }
}
