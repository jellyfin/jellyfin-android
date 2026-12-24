package org.jellyfin.mobile.player.ui

import android.view.ContextThemeWrapper
import android.view.View.MeasureSpec
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.test.platform.app.InstrumentationRegistry
import io.github.peerless2012.ass.AssTex
import org.jellyfin.mobile.R
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.FutureTask

class PlayerZoomControllerTest {
    @Test
    fun zoomFitsSubtitlesWithoutStretchingBitmaps() {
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
            assertEquals(frame.width, subtitles.width)
            assertEquals(player.height.toFloat(), subtitles.height * subtitles.scaleY, 1f)
            assertEquals(subtitles.scaleX, subtitles.scaleY, 0f)

            controller.setZoomEnabled(false)
            player.measure(exact(2400), exact(1080))
            player.layout(0, 0, 2400, 1080)
            assertEquals(1f, subtitles.scaleY, 0f)
        }
        instrumentation.runOnMainSync(check)
        check.get()
    }

    @Test
    fun clippedOutlineMovesWithTheTextButTheSignStaysInPlace() {
        val sign = AssTex(100, 300, 30, 40, 0)
        val outline = AssTex(100, 1160, 80, 56, 0)
        val text = AssTex(102, 1162, 76, 52, 0)
        val offsets = subtitleOffsets(arrayOf(sign, outline, text), 135, 1215, { it.y }, { it.h })
        assertArrayEquals(intArrayOf(0, -1, -1), offsets)
    }
}
